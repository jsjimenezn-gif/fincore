package pe.fincore.api_gateway.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.function.RequestPredicates;
import org.springframework.web.servlet.function.RouterFunction;
import org.springframework.web.servlet.function.ServerResponse;

import static org.springframework.cloud.gateway.server.mvc.filter.BeforeFilterFunctions.uri;
import static org.springframework.cloud.gateway.server.mvc.handler.GatewayRouterFunctions.route;
import static org.springframework.cloud.gateway.server.mvc.handler.HandlerFunctions.http;

@Configuration
public class RutasConfig {

    /** Solo el login de auth-service se expone hacia afuera; el resto de sus rutas es interno. */
    @Bean
    RouterFunction<ServerResponse> rutaLogin(@Value("${fincore.rutas.auth-uri}") String authUri) {
        return route("auth-login")
                .POST("/auth/login", http())
                .before(uri(authUri))
                .build();
    }

    @Bean
    RouterFunction<ServerResponse> rutaClientes(@Value("${fincore.rutas.customer-uri}") String customerUri) {
        return route("clientes")
                .route(RequestPredicates.path("/clientes").or(RequestPredicates.path("/clientes/**")), http())
                .before(uri(customerUri))
                .build();
    }
}
