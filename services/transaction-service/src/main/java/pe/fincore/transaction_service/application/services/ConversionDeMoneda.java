package pe.fincore.transaction_service.application.services;

import pe.fincore.transaction_service.application.exceptions.ClaveReutilizadaException;
import pe.fincore.transaction_service.application.exceptions.CotizacionNoEncontradaException;
import pe.fincore.transaction_service.application.exceptions.CuentaNoEncontradaException;
import pe.fincore.transaction_service.application.exceptions.OperacionRechazadaException;
import pe.fincore.transaction_service.application.exceptions.TransferenciaNoEncontradaException;
import pe.fincore.transaction_service.application.usecases.CambiarMonedaUseCase;
import pe.fincore.transaction_service.domain.model.AsientoContable;
import pe.fincore.transaction_service.domain.model.Cotizacion;
import pe.fincore.transaction_service.domain.model.CotizacionVencidaException;
import pe.fincore.transaction_service.domain.model.CotizacionYaUsadaException;
import pe.fincore.transaction_service.domain.model.CuentaLedger;
import pe.fincore.transaction_service.domain.model.CuentasPuente;
import pe.fincore.transaction_service.domain.model.Conversor;
import pe.fincore.transaction_service.domain.model.Dinero;
import pe.fincore.transaction_service.domain.model.EventoDeOperacion;
import pe.fincore.transaction_service.domain.model.FondosInsuficientesException;
import pe.fincore.transaction_service.domain.model.LibroContable;
import pe.fincore.transaction_service.domain.model.LimiteExcedidoException;
import pe.fincore.transaction_service.domain.model.LiquidezInsuficienteException;
import pe.fincore.transaction_service.domain.model.Moneda;
import pe.fincore.transaction_service.domain.model.TipoOperacion;
import pe.fincore.transaction_service.domain.model.Transferencia;
import pe.fincore.transaction_service.domain.ports.AcumuladoDiarioRepository;
import pe.fincore.transaction_service.domain.ports.CotizacionRepository;
import pe.fincore.transaction_service.domain.ports.CuentaGateway;
import pe.fincore.transaction_service.domain.ports.CuentaPorBloquear;
import pe.fincore.transaction_service.domain.ports.DatosDeCuenta;
import pe.fincore.transaction_service.domain.ports.EjecutorTransaccional;
import pe.fincore.transaction_service.domain.ports.IdempotenciaRepository;
import pe.fincore.transaction_service.domain.ports.LedgerRepository;
import pe.fincore.transaction_service.domain.ports.LimiteRepository;
import pe.fincore.transaction_service.domain.ports.ProveedorDeTipoDeCambio;
import pe.fincore.transaction_service.domain.ports.RegistroDeEventos;
import pe.fincore.transaction_service.domain.ports.RegistroIdempotencia;
import pe.fincore.transaction_service.domain.ports.Reloj;
import pe.fincore.transaction_service.domain.ports.TransferenciaRepository;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public class ConversionDeMoneda implements CambiarMonedaUseCase {

    private static final Duration VIGENCIA_DE_LA_CLAVE = Duration.ofHours(24);
    private static final ZoneId LIMA = ZoneId.of("America/Lima");

    private final LedgerRepository ledger;
    private final TransferenciaRepository transferencias;
    private final IdempotenciaRepository idempotencia;
    private final AcumuladoDiarioRepository acumulados;
    private final LimiteRepository limites;
    private final CuentaGateway cuentas;
    private final CotizacionRepository cotizaciones;
    private final ProveedorDeTipoDeCambio proveedor;
    private final EjecutorTransaccional transaccion;
    private final Reloj reloj;
    private final RegistroDeEventos eventos;
    private final Duration vigenciaDeLaCotizacion;

    public ConversionDeMoneda(LedgerRepository ledger, TransferenciaRepository transferencias,
                              IdempotenciaRepository idempotencia, AcumuladoDiarioRepository acumulados,
                              LimiteRepository limites, CuentaGateway cuentas, CotizacionRepository cotizaciones,
                              ProveedorDeTipoDeCambio proveedor, EjecutorTransaccional transaccion, Reloj reloj,
                              RegistroDeEventos eventos, Duration vigenciaDeLaCotizacion) {
        this.ledger = ledger;
        this.transferencias = transferencias;
        this.idempotencia = idempotencia;
        this.acumulados = acumulados;
        this.limites = limites;
        this.cuentas = cuentas;
        this.cotizaciones = cotizaciones;
        this.proveedor = proveedor;
        this.transaccion = transaccion;
        this.reloj = reloj;
        this.eventos = eventos;
        this.vigenciaDeLaCotizacion = vigenciaDeLaCotizacion;
    }

    @Override
    public Cotizacion cotizar(ComandoCotizacion comando) {
        Cotizacion cotizacion = Conversor.cotizar(comando.usuarioId(), comando.monto(), comando.monedaDestino(),
                proveedor.actual(), reloj.ahora(), vigenciaDeLaCotizacion);
        cotizaciones.guardar(cotizacion);
        return cotizacion;
    }

    @Override
    public ResultadoConversion convertir(ComandoConversion comando) {
        if (comando.usuarioId() == null || comando.clave() == null || comando.cuentaOrigenId() == null
                || comando.cuentaDestinoId() == null || comando.cotizacionId() == null) {
            throw new IllegalArgumentException("El usuario, la clave, las cuentas y la cotización son obligatorios");
        }
        if (comando.cuentaOrigenId().equals(comando.cuentaDestinoId())) {
            throw new IllegalArgumentException("La cuenta de origen y la de destino deben ser distintas");
        }
        String huella = Huella.de(TipoOperacion.CONVERSION, comando.cuentaOrigenId(), comando.cuentaDestinoId(),
                comando.cotizacionId());

        // 1) ¿Esta misma conversión ya se hizo? Entonces se devuelve el resultado de la primera vez.
        Optional<ResultadoConversion> previa = repetir(comando, huella);
        if (previa.isPresent()) {
            return previa.get();
        }

        // 2) Verificaciones previas (fuera de la transacción: no se mantienen bloqueos mientras se espera la red).
        Cotizacion cotizacion = cotizaciones.buscar(comando.cotizacionId()).orElseThrow(CotizacionNoEncontradaException::new);
        if (!cotizacion.usuarioId().equals(comando.usuarioId())) {
            throw new OperacionRechazadaException("La cotización pertenece a otro usuario");
        }
        DatosDeCuenta origen = validarCuenta(comando.cuentaOrigenId(), cotizacion.origen().moneda());
        DatosDeCuenta destino = validarCuenta(comando.cuentaDestinoId(), cotizacion.destino().moneda());
        if (!origen.clienteId().equals(destino.clienteId())) {
            throw new OperacionRechazadaException("La conversión solo puede hacerse entre cuentas del mismo cliente");
        }

        // 3) La conversión, como UNA sola transacción.
        return transaccion.ejecutar(() -> ejecutar(comando, huella, origen, destino));
    }

    private ResultadoConversion ejecutar(ComandoConversion comando, String huella, DatosDeCuenta origen,
                                         DatosDeCuenta destino) {
        Instant ahora = reloj.ahora();

        if (!idempotencia.reservar(comando.usuarioId(), comando.clave(), huella, ahora.plus(VIGENCIA_DE_LA_CLAVE))) {
            return repetir(comando, huella)
                    .orElseThrow(() -> new IllegalStateException("La clave existe pero no se pudo leer su resultado"));
        }

        // Se bloquea la cotización: si dos conversiones intentan usarla a la vez, la segunda espera y la encuentra usada.
        Cotizacion cotizacion = cotizaciones.bloquear(comando.cotizacionId()).orElseThrow(CotizacionNoEncontradaException::new);
        Moneda monedaOrigen = cotizacion.origen().moneda();
        Moneda monedaDestino = cotizacion.destino().moneda();

        Transferencia transferencia = Transferencia.iniciar(comando.usuarioId(), TipoOperacion.CONVERSION,
                comando.cuentaOrigenId(), comando.cuentaDestinoId(), cotizacion.origen());
        transferencias.guardar(transferencia);

        UUID puenteOrigenId = CuentasPuente.de(monedaOrigen);
        UUID puenteDestinoId = CuentasPuente.de(monedaDestino);
        Map<UUID, CuentaLedger> bloqueadas = ledger.bloquear(List.of(
                new CuentaPorBloquear(comando.cuentaOrigenId(), monedaOrigen),
                new CuentaPorBloquear(comando.cuentaDestinoId(), monedaDestino),
                new CuentaPorBloquear(puenteOrigenId, monedaOrigen),
                new CuentaPorBloquear(puenteDestinoId, monedaDestino)));
        CuentaLedger cuentaOrigen = bloqueadas.get(comando.cuentaOrigenId());
        CuentaLedger cuentaDestino = bloqueadas.get(comando.cuentaDestinoId());
        CuentaLedger puenteOrigen = bloqueadas.get(puenteOrigenId);
        CuentaLedger puenteDestino = bloqueadas.get(puenteDestinoId);
        LocalDate hoy = LocalDate.ofInstant(ahora, LIMA);

        try {
            if (cotizacion.yaFueUsada()) {
                throw new CotizacionYaUsadaException();
            }
            if (cotizacion.estaVencida(ahora)) {
                throw new CotizacionVencidaException();
            }
            Dinero acumulado = acumulados.bloquearYObtener(comando.cuentaOrigenId(), hoy, monedaOrigen);
            limites.buscar(monedaOrigen, origen.tipo())
                    .orElseThrow(() -> new IllegalStateException("No hay límites definidos para esa cuenta"))
                    .verificar(cotizacion.origen(), acumulado);
            try {
                puenteDestino.verificarPuedeDebitar(cotizacion.destino());
            } catch (FondosInsuficientesException e) {
                throw new LiquidezInsuficienteException();
            }

            // Los cuatro asientos: cada moneda cuadra por separado.
            List<AsientoContable> asientos = new ArrayList<>(LibroContable.mover(cuentaOrigen, puenteOrigen, cotizacion.origen()));
            asientos.addAll(LibroContable.mover(puenteDestino, cuentaDestino, cotizacion.destino()));
            ledger.guardar(cuentaOrigen);
            ledger.guardar(puenteOrigen);
            ledger.guardar(puenteDestino);
            ledger.guardar(cuentaDestino);
            transferencias.registrarAsientos(transferencia.id(), asientos);
            acumulados.sumar(comando.cuentaOrigenId(), hoy, cotizacion.origen());
            cotizaciones.marcarUsada(cotizacion.id(), transferencia.id());
            transferencia.completar();
        } catch (FondosInsuficientesException | LimiteExcedidoException | CotizacionVencidaException
                 | CotizacionYaUsadaException | LiquidezInsuficienteException e) {
            // Se rechaza ANTES de mover nada, y el rechazo queda registrado. La cotización NO se consume.
            transferencia.rechazar(e.getMessage());
        }
        transferencias.guardar(transferencia);
        idempotencia.vincular(comando.usuarioId(), comando.clave(), transferencia.id());
        eventos.registrar(EventoDeOperacion.de(transferencia, origen.clienteId(), destino.clienteId(), ahora));
        return new ResultadoConversion(transferencia, cotizacion, false);
    }

    private Optional<ResultadoConversion> repetir(ComandoConversion comando, String huella) {
        Optional<RegistroIdempotencia> registro = idempotencia.buscar(comando.usuarioId(), comando.clave());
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
        Cotizacion cotizacion = cotizaciones.buscar(comando.cotizacionId()).orElseThrow(CotizacionNoEncontradaException::new);
        return Optional.of(new ResultadoConversion(anterior, cotizacion, true));
    }

    private DatosDeCuenta validarCuenta(UUID cuentaId, Moneda moneda) {
        DatosDeCuenta datos = cuentas.consultar(cuentaId).orElseThrow(CuentaNoEncontradaException::new);
        if (!datos.activa()) {
            throw new OperacionRechazadaException("La cuenta no está activa (está bloqueada o cerrada)");
        }
        if (datos.moneda() != moneda) {
            throw new OperacionRechazadaException("La moneda de la cuenta no coincide con la de la cotización");
        }
        return datos;
    }
}
