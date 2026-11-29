package pe.fincore.auth_service.infrastructure.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import pe.fincore.auth_service.application.services.IniciarSesionService;
import pe.fincore.auth_service.application.usecases.IniciarSesionUseCase;
import pe.fincore.auth_service.domain.ports.EmisorToken;
import pe.fincore.auth_service.domain.ports.PasswordHasher;
import pe.fincore.auth_service.domain.ports.Reloj;
import pe.fincore.auth_service.domain.ports.UsuarioRepository;
import pe.fincore.auth_service.infrastructure.security.BCryptPasswordHasher;

import java.time.Instant;

@Configuration
public class AplicacionConfig {

    @Bean
    Reloj reloj() {
        return Instant::now;
    }

    @Bean
    PasswordHasher passwordHasher(@Value("${fincore.security.bcrypt-costo:12}") int costo) {
        return new BCryptPasswordHasher(costo);
    }

    @Bean
    IniciarSesionUseCase iniciarSesionUseCase(UsuarioRepository usuarios, PasswordHasher hasher,
                                              EmisorToken emisorToken, Reloj reloj) {
        return new IniciarSesionService(usuarios, hasher, emisorToken, reloj);
    }
}
