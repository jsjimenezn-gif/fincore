package pe.fincore.api_gateway.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import pe.fincore.api_gateway.seguridad.LimiteDeIntentosDeLogin;

import java.time.Clock;

@Configuration
public class LimitesConfig {

    /** Se ejecuta ANTES que la seguridad y que el enrutamiento: un intento de más ni siquiera llega a auth-service. */
    @Bean
    FilterRegistrationBean<LimiteDeIntentosDeLogin> limiteDeIntentosDeLogin(
            @Value("${fincore.login.max-intentos-por-minuto:10}") int maxIntentosPorMinuto) {
        FilterRegistrationBean<LimiteDeIntentosDeLogin> registro =
                new FilterRegistrationBean<>(new LimiteDeIntentosDeLogin(maxIntentosPorMinuto, Clock.systemUTC()));
        registro.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return registro;
    }
}
