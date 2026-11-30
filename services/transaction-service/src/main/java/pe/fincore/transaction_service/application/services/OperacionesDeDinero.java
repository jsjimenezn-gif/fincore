package pe.fincore.transaction_service.application.services;

import pe.fincore.transaction_service.application.exceptions.ClaveReutilizadaException;
import pe.fincore.transaction_service.application.exceptions.CuentaNoEncontradaException;
import pe.fincore.transaction_service.application.exceptions.OperacionRechazadaException;
import pe.fincore.transaction_service.application.exceptions.TransferenciaNoEncontradaException;
import pe.fincore.transaction_service.application.usecases.ConsultarUseCase;
import pe.fincore.transaction_service.application.usecases.OperarDineroUseCase;
import pe.fincore.transaction_service.domain.model.AsientoContable;
import pe.fincore.transaction_service.domain.model.CajaDelBanco;
import pe.fincore.transaction_service.domain.model.ClaveIdempotencia;
import pe.fincore.transaction_service.domain.model.CuentaLedger;
import pe.fincore.transaction_service.domain.model.Dinero;
import pe.fincore.transaction_service.domain.model.EventoDeOperacion;
import pe.fincore.transaction_service.domain.model.FondosInsuficientesException;
import pe.fincore.transaction_service.domain.model.LibroContable;
import pe.fincore.transaction_service.domain.model.LimiteExcedidoException;
import pe.fincore.transaction_service.domain.model.LimiteOperativo;
import pe.fincore.transaction_service.domain.model.Moneda;
import pe.fincore.transaction_service.domain.model.Movimiento;
import pe.fincore.transaction_service.domain.model.TipoCuenta;
import pe.fincore.transaction_service.domain.model.TipoOperacion;
import pe.fincore.transaction_service.domain.model.Transferencia;
import pe.fincore.transaction_service.domain.ports.AcumuladoDiarioRepository;
import pe.fincore.transaction_service.domain.ports.CuentaGateway;
import pe.fincore.transaction_service.domain.ports.CuentaPorBloquear;
import pe.fincore.transaction_service.domain.ports.DatosDeCuenta;
import pe.fincore.transaction_service.domain.ports.EjecutorTransaccional;
import pe.fincore.transaction_service.domain.ports.IdempotenciaRepository;
import pe.fincore.transaction_service.domain.ports.LedgerRepository;
import pe.fincore.transaction_service.domain.ports.LimiteRepository;
import pe.fincore.transaction_service.domain.ports.Reloj;
import pe.fincore.transaction_service.domain.ports.RegistroDeEventos;
import pe.fincore.transaction_service.domain.ports.RegistroIdempotencia;
import pe.fincore.transaction_service.domain.ports.TransferenciaRepository;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public class OperacionesDeDinero implements OperarDineroUseCase, ConsultarUseCase {

    private static final Duration VIGENCIA_DE_LA_CLAVE = Duration.ofHours(24);
    private static final ZoneId LIMA = ZoneId.of("America/Lima");
    private static final int MAX_MOVIMIENTOS = 100;

    private final LedgerRepository ledger;
    private final TransferenciaRepository transferencias;
    private final IdempotenciaRepository idempotencia;
    private final AcumuladoDiarioRepository acumulados;
    private final LimiteRepository limites;
    private final CuentaGateway cuentas;
    private final EjecutorTransaccional transaccion;
    private final Reloj reloj;
    private final RegistroDeEventos eventos;

    public OperacionesDeDinero(LedgerRepository ledger, TransferenciaRepository transferencias,
                               IdempotenciaRepository idempotencia, AcumuladoDiarioRepository acumulados,
                               LimiteRepository limites, CuentaGateway cuentas,
                               EjecutorTransaccional transaccion, Reloj reloj, RegistroDeEventos eventos) {
        this.ledger = ledger;
        this.transferencias = transferencias;
        this.idempotencia = idempotencia;
        this.acumulados = acumulados;
        this.limites = limites;
        this.cuentas = cuentas;
        this.transaccion = transaccion;
        this.reloj = reloj;
        this.eventos = eventos;
    }

    // ===================== operaciones =====================

    @Override
    public ResultadoOperacion depositar(ComandoDeposito comando) {
        Moneda moneda = monedaDe(comando.monto());
        return operar(new Operacion(comando.usuarioId(), comando.clave(), TipoOperacion.DEPOSITO,
                CajaDelBanco.de(moneda), comando.cuentaId(), comando.monto(), false, null), List.of(comando.cuentaId()));
    }

    @Override
    public ResultadoOperacion retirar(ComandoRetiro comando) {
        monedaDe(comando.monto());
        return operar(new Operacion(comando.usuarioId(), comando.clave(), TipoOperacion.RETIRO,
                comando.cuentaId(), CajaDelBanco.de(comando.monto().moneda()), comando.monto(), true,
                comando.cuentaId()), List.of(comando.cuentaId()));
    }

    @Override
    public ResultadoOperacion transferir(ComandoTransferencia comando) {
        monedaDe(comando.monto());
        return operar(new Operacion(comando.usuarioId(), comando.clave(), TipoOperacion.TRANSFERENCIA,
                comando.cuentaOrigenId(), comando.cuentaDestinoId(), comando.monto(), true,
                comando.cuentaOrigenId()), List.of(comando.cuentaOrigenId(), comando.cuentaDestinoId()));
    }

    /** Todo lo que define una operación de dinero. «cuentaDeLimite» es la cuenta a la que se le aplican los límites. */
    private record Operacion(UUID usuarioId, ClaveIdempotencia clave, TipoOperacion tipo, UUID origenId,
                             UUID destinoId, Dinero monto, boolean aplicaLimite, UUID cuentaDeLimite) {
    }

    private ResultadoOperacion operar(Operacion op, List<UUID> cuentasDeClientes) {
        if (op.usuarioId() == null || op.clave() == null || op.origenId() == null || op.destinoId() == null) {
            throw new IllegalArgumentException("El usuario, la clave y las cuentas son obligatorios");
        }
        if (op.origenId().equals(op.destinoId())) {
            throw new IllegalArgumentException("La cuenta de origen y la de destino deben ser distintas");
        }
        if (!op.monto().esMayorQueCero()) {
            throw new IllegalArgumentException("El monto debe ser mayor que cero");
        }
        String huella = Huella.de(op.tipo(), op.origenId(), op.destinoId(), op.monto());

        // 1) ¿Esta misma operación ya se hizo? Entonces se devuelve el resultado de la primera vez.
        Optional<ResultadoOperacion> previa = repetir(op.usuarioId(), op.clave(), huella);
        if (previa.isPresent()) {
            return previa.get();
        }

        // 2) Se verifican las cuentas con account-service. Se hace ANTES de abrir la transacción
        //    para no mantener bloqueos de la base de datos mientras se espera una respuesta de red.
        TipoCuenta tipoParaLimite = null;
        Map<UUID, UUID> clientePorCuenta = new HashMap<>();
        for (UUID cuentaId : cuentasDeClientes) {
            DatosDeCuenta datos = validarCuenta(cuentaId, op.monto().moneda());
            clientePorCuenta.put(cuentaId, datos.clienteId());
            if (cuentaId.equals(op.cuentaDeLimite())) {
                tipoParaLimite = datos.tipo();
            }
        }
        TipoCuenta tipoDeLimite = tipoParaLimite;

        // 3) El movimiento de dinero (y su aviso en la bandeja de salida), como UNA sola transacción.
        return transaccion.ejecutar(() -> ejecutarEnTransaccion(op, huella, tipoDeLimite, clientePorCuenta));
    }

    private ResultadoOperacion ejecutarEnTransaccion(Operacion op, String huella, TipoCuenta tipoDeLimite,
                                                     Map<UUID, UUID> clientePorCuenta) {
        Instant ahora = reloj.ahora();
        Moneda moneda = op.monto().moneda();

        if (!idempotencia.reservar(op.usuarioId(), op.clave(), huella, ahora.plus(VIGENCIA_DE_LA_CLAVE))) {
            // Otro intento idéntico ganó la carrera: se devuelve su resultado, sin mover dinero otra vez.
            return repetir(op.usuarioId(), op.clave(), huella)
                    .orElseThrow(() -> new IllegalStateException("La clave existe pero no se pudo leer su resultado"));
        }

        Transferencia transferencia = Transferencia.iniciar(op.usuarioId(), op.tipo(), op.origenId(),
                op.destinoId(), op.monto());
        transferencias.guardar(transferencia);

        Map<UUID, CuentaLedger> bloqueadas = ledger.bloquear(List.of(
                new CuentaPorBloquear(op.origenId(), moneda), new CuentaPorBloquear(op.destinoId(), moneda)));
        CuentaLedger origen = bloqueadas.get(op.origenId());
        CuentaLedger destino = bloqueadas.get(op.destinoId());
        LocalDate hoy = LocalDate.ofInstant(ahora, LIMA);

        try {
            if (op.aplicaLimite()) {
                Dinero acumulado = acumulados.bloquearYObtener(op.cuentaDeLimite(), hoy, moneda);
                LimiteOperativo limite = limites.buscar(moneda, tipoDeLimite)
                        .orElseThrow(() -> new IllegalStateException("No hay límites definidos para esa cuenta"));
                limite.verificar(op.monto(), acumulado);
            }
            List<AsientoContable> asientos = LibroContable.mover(origen, destino, op.monto());
            ledger.guardar(origen);
            ledger.guardar(destino);
            transferencias.registrarAsientos(transferencia.id(), asientos);
            if (op.aplicaLimite()) {
                acumulados.sumar(op.cuentaDeLimite(), hoy, op.monto());
            }
            transferencia.completar();
        } catch (FondosInsuficientesException | LimiteExcedidoException e) {
            // Se rechaza ANTES de mover nada, y el rechazo queda registrado.
            transferencia.rechazar(e.getMessage());
        }
        transferencias.guardar(transferencia);
        idempotencia.vincular(op.usuarioId(), op.clave(), transferencia.id());
        // El aviso se guarda en la MISMA transacción: o se guardan el movimiento y el aviso, o ninguno.
        eventos.registrar(EventoDeOperacion.de(transferencia, clientePorCuenta.get(op.origenId()),
                clientePorCuenta.get(op.destinoId()), ahora));
        return new ResultadoOperacion(transferencia, false);
    }

    private Optional<ResultadoOperacion> repetir(UUID usuarioId, ClaveIdempotencia clave, String huella) {
        Optional<RegistroIdempotencia> registro = idempotencia.buscar(usuarioId, clave);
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

    private DatosDeCuenta validarCuenta(UUID cuentaId, Moneda moneda) {
        DatosDeCuenta datos = cuentas.consultar(cuentaId).orElseThrow(CuentaNoEncontradaException::new);
        if (!datos.activa()) {
            throw new OperacionRechazadaException("La cuenta no está activa (está bloqueada o cerrada)");
        }
        if (datos.moneda() != moneda) {
            throw new OperacionRechazadaException("La moneda de la operación no coincide con la de la cuenta");
        }
        return datos;
    }

    private Moneda monedaDe(Dinero monto) {
        if (monto == null) {
            throw new IllegalArgumentException("El monto es obligatorio");
        }
        return monto.moneda();
    }

    // ===================== consultas =====================

    @Override
    public SaldoDeCuenta saldo(UUID cuentaId) {
        DatosDeCuenta datos = cuentas.consultar(cuentaId).orElseThrow(CuentaNoEncontradaException::new);
        Dinero cero = Dinero.cero(datos.moneda());
        return ledger.buscar(cuentaId)
                .map(l -> new SaldoDeCuenta(cuentaId, l.moneda(), l.saldoContable(), l.saldoReservado(), l.saldoDisponible()))
                .orElse(new SaldoDeCuenta(cuentaId, datos.moneda(), cero, cero, cero));
    }

    @Override
    public List<Movimiento> movimientos(UUID cuentaId, Long antesDeId, int limite) {
        cuentas.consultar(cuentaId).orElseThrow(CuentaNoEncontradaException::new);
        int limiteSeguro = Math.min(Math.max(limite, 1), MAX_MOVIMIENTOS);
        return transferencias.movimientos(cuentaId, antesDeId, limiteSeguro);
    }

    @Override
    public Transferencia transferencia(UUID id) {
        return transferencias.buscarPorId(id).orElseThrow(TransferenciaNoEncontradaException::new);
    }
}
