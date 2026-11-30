package pe.fincore.notification_service.domain.ports;

import java.time.Instant;

public record NotificacionGuardada(long id, String plantilla, String canal, String asunto, String mensaje,
                                   String estado, Instant creadaEn) {
}
