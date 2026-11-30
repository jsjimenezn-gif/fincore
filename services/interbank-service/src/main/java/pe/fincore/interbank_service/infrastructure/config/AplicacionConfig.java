package pe.fincore.interbank_service.infrastructure.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import pe.fincore.interbank_service.application.services.EnviosService;
import pe.fincore.interbank_service.domain.ports.EnvioRepository;
import pe.fincore.interbank_service.domain.ports.Reloj;

import java.time.Duration;
import java.time.Instant;

@Configuration
public class AplicacionConfig {

    @Bean
    Reloj reloj() {
        return Instant::now;
    }

    @Bean
    EnviosService enviosService(EnvioRepository envios, Reloj reloj,
                                @Value("${fincore.camara.demora-segundos:3}") long segundos) {
        return new EnviosService(envios, reloj, Duration.ofSeconds(segundos));
    }
}
