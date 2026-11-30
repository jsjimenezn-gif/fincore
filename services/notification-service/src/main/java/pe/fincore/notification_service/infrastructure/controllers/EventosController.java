package pe.fincore.notification_service.infrastructure.controllers;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import pe.fincore.notification_service.application.services.NotificacionesService;

@RestController
public class EventosController {

    private final NotificacionesService notificaciones;
    private final ClaveInterna claveInterna;

    public EventosController(NotificacionesService notificaciones, ClaveInterna claveInterna) {
        this.notificaciones = notificaciones;
        this.claveInterna = claveInterna;
    }

    @PostMapping("/eventos")
    public ResponseEntity<ResultadoProcesamiento> recibir(
            @RequestHeader(name = "X-Internal-Key", required = false) String clave,
            @RequestBody EventoRecibido evento) {
        claveInterna.exigir(clave);
        int enviadas = notificaciones.procesar(evento.aOperacion());
        return ResponseEntity.status(enviadas > 0 ? HttpStatus.CREATED : HttpStatus.OK)
                .body(new ResultadoProcesamiento(enviadas));
    }
}
