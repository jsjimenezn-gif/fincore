package pe.fincore.transaction_service.domain.model;

import java.time.Instant;
import java.util.UUID;

/**
 * El aviso que se deja en la bandeja de salida cuando una operación termina (completada o rechazada).
 * Los clientes pueden ser nulos: la caja del banco no tiene cliente.
 */
public record EventoDeOperacion(UUID eventoId, String tipoEvento, Instant ocurridoEn, UUID usuarioId,
                                UUID transferenciaId, TipoOperacion tipoOperacion, UUID cuentaOrigenId,
                                UUID cuentaDestinoId, UUID clienteOrigenId, UUID clienteDestinoId, Dinero monto,
                                EstadoTransferencia estado, String motivo) {

    public static final String OPERACION_COMPLETADA = "OPERACION_COMPLETADA";
    public static final String OPERACION_RECHAZADA = "OPERACION_RECHAZADA";
    public static final String OPERACION_REVERSADA = "OPERACION_REVERSADA";

    public static EventoDeOperacion de(Transferencia t, UUID clienteOrigenId, UUID clienteDestinoId, Instant ahora) {
        String tipo = switch (t.estado()) {
            case COMPLETADA -> OPERACION_COMPLETADA;
            case REVERSADA -> OPERACION_REVERSADA;
            default -> OPERACION_RECHAZADA;
        };
        return new EventoDeOperacion(UUID.randomUUID(), tipo, ahora, t.usuarioId(), t.id(), t.tipo(),
                t.cuentaOrigenId(), t.cuentaDestinoId(), clienteOrigenId, clienteDestinoId, t.monto(), t.estado(),
                t.motivo());
    }
}
