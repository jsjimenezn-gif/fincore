package pe.fincore.audit_service.infrastructure.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import pe.fincore.audit_service.application.services.AuditoriaService;
import pe.fincore.audit_service.domain.ports.AuditoriaRepository;

@Configuration
public class AplicacionConfig {

    @Bean
    AuditoriaService auditoriaService(AuditoriaRepository registros) {
        return new AuditoriaService(registros);
    }
}
