package pe.fincore.auth_service.infrastructure.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;

@Configuration
@EnableWebSecurity
public class SeguridadConfig {

    @Bean
    SecurityFilterChain cadenaDeFiltros(HttpSecurity http) throws Exception {
        return http
                // API sin cookies ni sesión: no hay nada que un ataque CSRF pueda aprovechar.
                .csrf(AbstractHttpConfigurer::disable) // NOSONAR java:S4502 - API sin estado: el token viaja en la cabecera Authorization, no en cookies; CSRF no aplica
                .sessionManagement(sesion -> sesion.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .exceptionHandling(e -> e.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                .authorizeHttpRequests(reglas -> reglas
                        .requestMatchers(HttpMethod.POST, "/auth/login").permitAll()
                        .requestMatchers(HttpMethod.GET, "/auth/.well-known/jwks.json").permitAll()
                        .requestMatchers("/actuator/health", "/actuator/health/**", "/actuator/prometheus").permitAll()
                        .anyRequest().authenticated())
                .build();
    }

    /**
     * El login lo resuelve nuestro caso de uso, no el mecanismo de usuarios de Spring.
     * Declarar este bean evita que Spring cree un usuario por defecto con una clave generada.
     */
    @Bean
    UserDetailsService sinUsuariosDeSpring() {
        return username -> {
            throw new UsernameNotFoundException("La autenticación la gestiona el caso de uso IniciarSesion"); // NOSONAR java:S5804 - este servicio nunca se usa para autenticar; el login real responde igual si el usuario no existe o la clave es incorrecta
        };
    }
}
