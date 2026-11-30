package pe.fincore.notification_service.infrastructure.controllers;

import pe.fincore.notification_service.domain.ports.NotificacionGuardada;

public record NotificacionResponse(long id, String plantilla, String canal, String asunto, String mensaje,
                                   String estado, String creadaEn) {

    static NotificacionResponse de(NotificacionGuardada n) {
        return new NotificacionResponse(n.id(), n.plantilla(), n.canal(), n.asunto(), n.mensaje(), n.estado(),
                n.creadaEn().toString());
    }
}
