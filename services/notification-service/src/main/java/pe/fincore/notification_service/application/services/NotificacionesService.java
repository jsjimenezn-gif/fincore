package pe.fincore.notification_service.application.services;

import pe.fincore.notification_service.domain.model.Notificacion;
import pe.fincore.notification_service.domain.model.OperacionNotificable;
import pe.fincore.notification_service.domain.model.PlantillasDeNotificacion;
import pe.fincore.notification_service.domain.ports.EnvioDeNotificacion;
import pe.fincore.notification_service.domain.ports.NotificacionGuardada;
import pe.fincore.notification_service.domain.ports.NotificacionRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public class NotificacionesService {

    private static final int MAX_NOTIFICACIONES = 100;

    private final NotificacionRepository notificaciones;
    private final EnvioDeNotificacion envio;

    public NotificacionesService(NotificacionRepository notificaciones, EnvioDeNotificacion envio) {
        this.notificaciones = notificaciones;
        this.envio = envio;
    }

    /**
     * Crea y envía los avisos de una operación. Devuelve cuántos se enviaron AHORA (0 si todo era un repetido).
     * Si el envío falla, la notificación queda pendiente y el siguiente intento del mismo aviso la completa.
     */
    public int procesar(OperacionNotificable operacion) {
        int enviadas = 0;
        for (Notificacion notificacion : PlantillasDeNotificacion.para(operacion)) {
            Optional<Long> id = notificaciones.reservar(notificacion);
            if (id.isPresent()) {
                envio.enviar(notificacion);
                notificaciones.marcarEnviada(id.get());
                enviadas++;
            }
        }
        return enviadas;
    }

    public List<NotificacionGuardada> delCliente(UUID clienteId, int limite) {
        return notificaciones.delCliente(clienteId, Math.min(Math.max(limite, 1), MAX_NOTIFICACIONES));
    }
}
