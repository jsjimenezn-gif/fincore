package pe.fincore.transaction_service.application.services;

import pe.fincore.transaction_service.domain.model.AsientoContable;
import pe.fincore.transaction_service.domain.model.CciDestino;
import pe.fincore.transaction_service.domain.model.CuentaLedger;
import pe.fincore.transaction_service.domain.model.Dinero;
import pe.fincore.transaction_service.domain.model.EstadoTransferencia;
import pe.fincore.transaction_service.domain.model.EventoDeOperacion;
import pe.fincore.transaction_service.domain.model.Moneda;
import pe.fincore.transaction_service.domain.model.TipoAsiento;
import pe.fincore.transaction_service.domain.model.Transferencia;
import pe.fincore.transaction_service.domain.ports.AcumuladoDiarioRepository;
import pe.fincore.transaction_service.domain.ports.CamaraInterbancaria;
import pe.fincore.transaction_service.domain.ports.CuentaPorBloquear;
import pe.fincore.transaction_service.domain.ports.EjecutorTransaccional;
import pe.fincore.transaction_service.domain.ports.EnvioACamara;
import pe.fincore.transaction_service.domain.ports.InterbancariaPendiente;
import pe.fincore.transaction_service.domain.ports.InterbancariaRepository;
import pe.fincore.transaction_service.domain.ports.LedgerRepository;
import pe.fincore.transaction_service.domain.ports.RegistroDeEventos;
import pe.fincore.transaction_service.domain.ports.Reloj;
import pe.fincore.transaction_service.domain.ports.RespuestaDeCamara;
import pe.fincore.transaction_service.domain.ports.TransferenciaRepository;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Pasos 2 y 3 de la saga, en segundo plano: enviar la orden a la cámara y, según su respuesta, CONFIRMAR el
 * dinero (sale de la cuenta) o REVERTIR (se libera la reserva). Cada paso se puede repetir sin hacer daño.
 */
public class AvanceDeInterbancarias {

    private static final String MOTIVO_POR_DEFECTO = "La entidad destino rechazó la operación";
    private static final int ESPERA_ENTRE_CONSULTAS = 2;

    private final LedgerRepository ledger;
    private final TransferenciaRepository transferencias;
    private final AcumuladoDiarioRepository acumulados;
    private final InterbancariaRepository saga;
    private final CamaraInterbancaria camara;
    private final EjecutorTransaccional transaccion;
    private final Reloj reloj;
    private final RegistroDeEventos eventos;
    private final int lote;
    private final int maxIntentos;

    public AvanceDeInterbancarias(LedgerRepository ledger, TransferenciaRepository transferencias,
                                  AcumuladoDiarioRepository acumulados, InterbancariaRepository saga,
                                  CamaraInterbancaria camara, EjecutorTransaccional transaccion, Reloj reloj,
                                  RegistroDeEventos eventos, int lote, int maxIntentos) {
        this.ledger = ledger;
        this.transferencias = transferencias;
        this.acumulados = acumulados;
        this.saga = saga;
        this.camara = camara;
        this.transaccion = transaccion;
        this.reloj = reloj;
        this.eventos = eventos;
        this.lote = lote;
        this.maxIntentos = maxIntentos;
    }

    /** Devuelve cuántas operaciones avanzaron un paso. */
    public int procesarPendientes() {
        int avanzadas = 0;
        for (InterbancariaPendiente pendiente : saga.reclamar(lote)) {
            try {
                if (avanzar(pendiente)) {
                    avanzadas++;
                }
            } catch (RuntimeException e) {
                // El dinero sigue reservado y seguro: solo se reintenta más tarde, con esperas crecientes.
                saga.registrarFallo(pendiente.transferenciaId(), pendiente.intentos(), e.getMessage(), maxIntentos);
            }
        }
        return avanzadas;
    }

    private boolean avanzar(InterbancariaPendiente p) {
        Transferencia transferencia = transferencias.buscarPorId(p.transferenciaId()).orElseThrow();
        if (transferencia.estado() != EstadoTransferencia.EN_PROCESO) {
            saga.marcarResuelta(p.transferenciaId());
            return false;
        }
        if (!p.enviada()) {
            camara.enviar(new EnvioACamara(transferencia.id(), new CciDestino(p.cciDestino()), transferencia.monto()));
            saga.marcarEnviada(transferencia.id());
            return true;
        }
        RespuestaDeCamara respuesta = camara.consultar(transferencia.id());
        switch (respuesta.estado()) {
            case "ACEPTADA" -> {
                transaccion.ejecutar(() -> confirmar(p));
                return true;
            }
            case "RECHAZADA" -> {
                String motivo = respuesta.motivo() == null || respuesta.motivo().isBlank() ? MOTIVO_POR_DEFECTO : respuesta.motivo();
                transaccion.ejecutar(() -> revertir(p, motivo));
                return true;
            }
            default -> {
                if (reloj.ahora().isAfter(p.venceEn())) {
                    // Sin respuesta en el plazo: NO se adivina. Pasa a revisión manual y el dinero sigue reservado.
                    saga.ponerEnRevision(transferencia.id(), "La cámara no respondió dentro del plazo");
                } else {
                    saga.reprogramar(transferencia.id(), ESPERA_ENTRE_CONSULTAS);
                }
                return false;
            }
        }
    }

    private Void confirmar(InterbancariaPendiente p) {
        Transferencia actual = transferencias.buscarPorId(p.transferenciaId()).orElseThrow();
        if (actual.estado() != EstadoTransferencia.EN_PROCESO) {
            return null;
        }
        Moneda moneda = actual.monto().moneda();
        Dinero monto = actual.monto();
        Map<UUID, CuentaLedger> bloqueadas = ledger.bloquear(List.of(
                new CuentaPorBloquear(actual.cuentaOrigenId(), moneda),
                new CuentaPorBloquear(actual.cuentaDestinoId(), moneda)));
        CuentaLedger origen = bloqueadas.get(actual.cuentaOrigenId());
        CuentaLedger cce = bloqueadas.get(actual.cuentaDestinoId());

        // Ahora sí: el dinero apartado SALE de la cuenta del cliente y queda a favor de la cámara.
        origen.confirmarReserva(monto);
        cce.acreditar(monto);
        ledger.guardar(origen);
        ledger.guardar(cce);
        transferencias.registrarAsientos(actual.id(), List.of(
                new AsientoContable(origen.cuentaId(), TipoAsiento.DEBITO, monto),
                new AsientoContable(cce.cuentaId(), TipoAsiento.CREDITO, monto)));
        actual.completar();
        transferencias.guardar(actual);
        saga.marcarResuelta(actual.id());
        eventos.registrar(EventoDeOperacion.de(actual, p.clienteOrigenId(), null, reloj.ahora()));
        return null;
    }

    private Void revertir(InterbancariaPendiente p, String motivo) {
        Transferencia actual = transferencias.buscarPorId(p.transferenciaId()).orElseThrow();
        if (actual.estado() != EstadoTransferencia.EN_PROCESO) {
            return null;
        }
        Dinero monto = actual.monto();
        Map<UUID, CuentaLedger> bloqueadas = ledger.bloquear(List.of(
                new CuentaPorBloquear(actual.cuentaOrigenId(), monto.moneda())));
        CuentaLedger origen = bloqueadas.get(actual.cuentaOrigenId());

        // El dinero nunca salió: solo se libera lo apartado y se devuelve el cupo diario que se había consumido.
        origen.liberarReserva(monto);
        ledger.guardar(origen);
        acumulados.restar(actual.cuentaOrigenId(), p.fechaSolicitud(), monto);
        actual.revertir(motivo);
        transferencias.guardar(actual);
        saga.marcarResuelta(actual.id());
        eventos.registrar(EventoDeOperacion.de(actual, p.clienteOrigenId(), null, reloj.ahora()));
        return null;
    }
}
