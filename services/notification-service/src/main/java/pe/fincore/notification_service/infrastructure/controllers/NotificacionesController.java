package pe.fincore.notification_service.infrastructure.controllers;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import pe.fincore.notification_service.application.services.NotificacionesService;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/notificaciones")
public class NotificacionesController {

    private final NotificacionesService notificaciones;

    public NotificacionesController(NotificacionesService notificaciones) {
        this.notificaciones = notificaciones;
    }

    @GetMapping
    public List<NotificacionResponse> delCliente(@RequestParam UUID clienteId,
                                                 @RequestParam(defaultValue = "20") int limite) {
        return notificaciones.delCliente(clienteId, limite).stream().map(NotificacionResponse::de).toList();
    }
}
