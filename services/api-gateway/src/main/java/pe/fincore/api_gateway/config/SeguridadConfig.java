package pe.fincore.api_gateway.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;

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
                .authorizeHttpRequests(reglas -> reglas
                        .requestMatchers(HttpMethod.POST, "/auth/login").permitAll()
                        .requestMatchers("/actuator/health", "/actuator/health/**").permitAll()
                        .requestMatchers("/clientes", "/clientes/**").hasRole("OPERADOR")
                        .requestMatchers("/cuentas", "/cuentas/**").hasRole("OPERADOR")
                        .requestMatchers("/transferencias/**", "/depositos/**", "/retiros/**", "/saldos/**", "/cotizaciones/**", "/conversiones/**",
                                "/transferencias-interbancarias/**", "/conciliaciones/**").hasRole("OPERADOR")
                        .requestMatchers("/auditoria", "/auditoria/**").hasRole("AUDITOR")
                        .requestMatchers("/notificaciones", "/notificaciones/**").hasRole("OPERADOR")
                        // Lo que no se permite expresamente queda cerrado.
                        .anyRequest().denyAll())
                .oauth2ResourceServer(servidor -> servidor
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(convertidorDeRoles())))
                .build();
    }

    /** Verifica la firma con las claves públicas de auth-service, y que el emisor y la fecha sean correctos. */
    @Bean
    JwtDecoder jwtDecoder(@Value("${fincore.seguridad.jwks-uri}") String jwksUri,
                          @Value("${fincore.seguridad.emisor}") String emisor) {
        NimbusJwtDecoder decodificador = NimbusJwtDecoder.withJwkSetUri(jwksUri).build();
        decodificador.setJwtValidator(JwtValidators.createDefaultWithIssuer(emisor));
        return decodificador;
    }

    /** Convierte la lista «roles» del token (por ejemplo ["OPERADOR"]) en la autoridad ROLE_OPERADOR. */
    private JwtAuthenticationConverter convertidorDeRoles() {
        JwtGrantedAuthoritiesConverter autoridades = new JwtGrantedAuthoritiesConverter();
        autoridades.setAuthoritiesClaimName("roles");
        autoridades.setAuthorityPrefix("ROLE_");
        JwtAuthenticationConverter convertidor = new JwtAuthenticationConverter();
        convertidor.setJwtGrantedAuthoritiesConverter(autoridades);
        return convertidor;
    }
}
