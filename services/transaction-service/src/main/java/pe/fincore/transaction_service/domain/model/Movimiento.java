package pe.fincore.transaction_service.domain.model;

import java.time.Instant;
import java.util.UUID;

/** Una línea del historial de una cuenta. */
public record Movimiento(long id, UUID transferenciaId, TipoAsiento tipo, Dinero monto, Instant fecha) {
}
