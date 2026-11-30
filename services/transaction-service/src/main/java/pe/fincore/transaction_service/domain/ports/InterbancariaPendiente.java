package pe.fincore.transaction_service.domain.ports;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record InterbancariaPendiente(UUID transferenciaId, UUID clienteOrigenId, String cciDestino,
                                     LocalDate fechaSolicitud, Instant venceEn, boolean enviada, int intentos) {
}
