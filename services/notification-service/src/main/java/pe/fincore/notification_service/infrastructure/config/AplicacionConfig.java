package pe.fincore.notification_service.infrastructure.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import pe.fincore.notification_service.application.services.NotificacionesService;
import pe.fincore.notification_service.domain.ports.EnvioDeNotificacion;
import pe.fincore.notification_service.domain.ports.NotificacionRepository;

@Configuration
public class AplicacionConfig {

    @Bean
    NotificacionesService notificacionesService(NotificacionRepository notificaciones, EnvioDeNotificacion envio) {
        return new NotificacionesService(notificaciones, envio);
    }
}
