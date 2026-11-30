package pe.fincore.notification_service.domain.ports;

import pe.fincore.notification_service.domain.model.Notificacion;

public interface EnvioDeNotificacion {

    /** Envía el aviso. Debe lanzar una excepción si no se pudo enviar. */
    void enviar(Notificacion notificacion);
}
