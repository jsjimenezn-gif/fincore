package pe.fincore.notification_service.domain.model;

import java.util.UUID;

public record Notificacion(UUID eventoId, UUID clienteId, String plantilla, String asunto, String mensaje) {
}
