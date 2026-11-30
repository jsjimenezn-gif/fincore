package pe.fincore.transaction_service.application.services;

import pe.fincore.transaction_service.application.exceptions.ClaveReutilizadaException;
import pe.fincore.transaction_service.application.exceptions.CuentaNoEncontradaException;
import pe.fincore.transaction_service.application.exceptions.OperacionRechazadaException;
import pe.fincore.transaction_service.application.exceptions.TransferenciaNoEncontradaException;
import pe.fincore.transaction_service.application.usecases.OperarDineroUseCase.ResultadoOperacion;
import pe.fincore.transaction_service.application.usecases.OperarInterbancarioUseCase;
import pe.fincore.transaction_service.domain.model.CciDestino;
import pe.fincore.transaction_service.domain.model.CuentaLedger;
import pe.fincore.transaction_service.domain.model.CuentasCce;
import pe.fincore.transaction_service.domain.model.Dinero;
import pe.fincore.transaction_service.domain.model.EventoDeOperacion;
import pe.fincore.transaction_service.domain.model.FondosInsuficientesException;
import pe.fincore.transaction_service.domain.model.LimiteExcedidoException;
import pe.fincore.transaction_service.domain.model.Moneda;
import pe.fincore.transaction_service.domain.model.TipoOperacion;
import pe.fincore.transaction_service.domain.model.Transferencia;
import pe.fincore.transaction_service.domain.ports.AcumuladoDiarioRepository;
import pe.fincore.transaction_service.domain.ports.CuentaGateway;
import pe.fincore.transaction_service.domain.ports.CuentaPorBloquear;
import pe.fincore.transaction_service.domain.ports.DatosDeCuenta;
import pe.fincore.transaction_service.domain.ports.EjecutorTransaccional;
import pe.fincore.transaction_service.domain.ports.IdempotenciaRepository;
import pe.fincore.transaction_service.domain.ports.InterbancariaRepository;
import pe.fincore.transaction_service.domain.ports.LedgerRepository;
import pe.fincore.transaction_service.domain.ports.LimiteRepository;
import pe.fincore.transaction_service.domain.ports.RegistroDeEventos;
import pe.fincore.transaction_service.domain.ports.RegistroIdempotencia;
import pe.fincore.transaction_service.domain.ports.Reloj;
import pe.fincore.transaction_service.domain.ports.TransferenciaRepository;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Paso 1 de la saga: reservar el dinero y dejar la operación EN_PROCESO. */
public class TransferenciasInterbancarias implements OperarInterbancarioUseCase {

    private static final Duration VIGENCIA_DE_LA_CLAVE = Duration.ofHours(24);
    private static final ZoneId LIMA = ZoneId.of("America/Lima");

    private final LedgerRepository ledger;
    private final TransferenciaRepository transferencias;
    private final IdempotenciaRepository idempotencia;
    private final AcumuladoDiarioRepository acumulados;
    private final LimiteRepository limites;
    private final CuentaGateway cuentas;
    private final InterbancariaRepository saga;
    private final EjecutorTransaccional transaccion;
    private final Reloj reloj;
    private final RegistroDeEventos eventos;
    private final Duration plazo;

    public TransferenciasInterbancarias(LedgerRepository ledger, TransferenciaRepository transferencias,
                                        IdempotenciaRepository idempotencia, AcumuladoDiarioRepository acumulados,
                                        LimiteRepository limites, CuentaGateway cuentas, InterbancariaRepository saga,
                                        EjecutorTransaccional transaccion, Reloj reloj, RegistroDeEventos eventos,
                                        Duration plazo) {
        this.ledger = ledger;
        this.transferencias = transferencias;
        this.idempotencia = idempotencia;
        this.acumulados = acumulados;
        this.limites = limites;
        this.cuentas = cuentas;
        this.saga = saga;
        this.transaccion = transaccion;
        this.reloj = reloj;
        this.eventos = eventos;
        this.plazo = plazo;
    }

    @Override
    public ResultadoOperacion solicitar(ComandoInterbancario c) {
        if (c.usuarioId() == null || c.clave() == null || c.cuentaOrigenId() == null || c.cciDestino() == null
                || c.monto() == null) {
            throw new IllegalArgumentException("El usuario, la clave, la cuenta, el CCI y el monto son obligatorios");
        }
        if (!c.cciDestino().esDeOtroBanco()) {
            throw new IllegalArgumentException("El CCI es de nuestro banco: use una transferencia interna");
        }
        if (!c.monto().esMayorQueCero()) {
            throw new IllegalArgumentException("El monto debe ser mayor que cero");
        }
        String huella = Huella.de(TipoOperacion.INTERBANCARIA, c.cuentaOrigenId(), c.cciDestino().valor(), c.monto());

        Optional<ResultadoOperacion> previa = repetir(c, huella);
        if (previa.isPresent()) {
            return previa.get();
        }

        // Verificación de la cuenta fuera de la transacción: no se mantienen bloqueos mientras se espera la red.
        DatosDeCuenta origen = cuentas.consultar(c.cuentaOrigenId()).orElseThrow(CuentaNoEncontradaException::new);
        if (!origen.activa()) {
            throw new OperacionRechazadaException("La cuenta no está activa (está bloqueada o cerrada)");
        }
        if (origen.moneda() != c.monto().moneda()) {
            throw new OperacionRechazadaException("La moneda de la operación no coincide con la de la cuenta");
        }
        return transaccion.ejecutar(() -> ejecutar(c, huella, origen));
    }

    private ResultadoOperacion ejecutar(ComandoInterbancario c, String huella, DatosDeCuenta origen) {
        Instant ahora = reloj.ahora();
        Moneda moneda = c.monto().moneda();
        LocalDate hoy = LocalDate.ofInstant(ahora, LIMA);

        if (!idempotencia.reservar(c.usuarioId(), c.clave(), huella, ahora.plus(VIGENCIA_DE_LA_CLAVE))) {
            return repetir(c, huella)
                    .orElseThrow(() -> new IllegalStateException("La clave existe pero no se pudo leer su resultado"));
        }

        Transferencia transferencia = Transferencia.iniciar(c.usuarioId(), TipoOperacion.INTERBANCARIA,
                c.cuentaOrigenId(), CuentasCce.de(moneda), c.monto());
        transferencias.guardar(transferencia);

        Map<UUID, CuentaLedger> bloqueadas = ledger.bloquear(List.of(new CuentaPorBloquear(c.cuentaOrigenId(), moneda)));
        CuentaLedger cuentaOrigen = bloqueadas.get(c.cuentaOrigenId());

        try {
            Dinero acumulado = acumulados.bloquearYObtener(c.cuentaOrigenId(), hoy, moneda);
            limites.buscar(moneda, origen.tipo())
                    .orElseThrow(() -> new IllegalStateException("No hay límites definidos para esa cuenta"))
                    .verificar(c.monto(), acumulado);
            // El dinero NO sale todavía: se aparta. Si el otro banco rechaza, se libera sin perder nada.
            cuentaOrigen.reservar(c.monto());
            ledger.guardar(cuentaOrigen);
            acumulados.sumar(c.cuentaOrigenId(), hoy, c.monto());
            transferencia.iniciarEnvioExterno();
            transferencias.guardar(transferencia);
            saga.crear(transferencia.id(), origen.clienteId(), c.cciDestino().valor(), hoy, ahora.plus(plazo));
        } catch (FondosInsuficientesException | LimiteExcedidoException e) {
            transferencia.rechazar(e.getMessage());
            transferencias.guardar(transferencia);
            eventos.registrar(EventoDeOperacion.de(transferencia, origen.clienteId(), null, ahora));
        }
        idempotencia.vincular(c.usuarioId(), c.clave(), transferencia.id());
        return new ResultadoOperacion(transferencia, false);
    }

    private Optional<ResultadoOperacion> repetir(ComandoInterbancario c, String huella) {
        Optional<RegistroIdempotencia> registro = idempotencia.buscar(c.usuarioId(), c.clave());
        if (registro.isEmpty()) {
            return Optional.empty();
        }
        if (!registro.get().huella().equals(huella)) {
            throw new ClaveReutilizadaException();
        }
        if (registro.get().transferenciaId() == null) {
            return Optional.empty();
        }
        Transferencia anterior = transferencias.buscarPorId(registro.get().transferenciaId())
                .orElseThrow(TransferenciaNoEncontradaException::new);
        return Optional.of(new ResultadoOperacion(anterior, true));
    }
}
