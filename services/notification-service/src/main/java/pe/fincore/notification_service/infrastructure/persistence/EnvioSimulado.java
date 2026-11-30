package pe.fincore.notification_service.infrastructure.persistence;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import pe.fincore.notification_service.domain.model.Notificacion;
import pe.fincore.notification_service.domain.ports.EnvioDeNotificacion;

/**
 * SIMULADO: no envía ningún correo real, solo lo deja anotado en el log. En producción se reemplazaría por un
 * servicio de correo real (por ejemplo, Azure Communication Services) sin tocar el resto del programa.
 */
@Component
public class EnvioSimulado implements EnvioDeNotificacion {

    private static final Logger LOG = LoggerFactory.getLogger(EnvioSimulado.class);

    @Override
    public void enviar(Notificacion notificacion) {
        LOG.info("[CORREO SIMULADO] cliente={} asunto='{}'", notificacion.clienteId(), notificacion.asunto());
    }
}
