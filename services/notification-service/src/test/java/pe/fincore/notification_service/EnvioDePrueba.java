package pe.fincore.notification_service;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import pe.fincore.notification_service.domain.ports.EnvioDeNotificacion;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/** Un «servicio de correo» de mentira: cuenta los envíos y puede fallar a pedido. */
@TestConfiguration
public class EnvioDePrueba {

    public static final AtomicInteger ENVIOS = new AtomicInteger();
    public static final AtomicBoolean FALLAR = new AtomicBoolean(false);

    @Bean
    @Primary
    EnvioDeNotificacion envioDePrueba() {
        return notificacion -> {
            if (FALLAR.get()) {
                throw new IllegalStateException("Fallo simulado del correo");
            }
            ENVIOS.incrementAndGet();
        };
    }
}
