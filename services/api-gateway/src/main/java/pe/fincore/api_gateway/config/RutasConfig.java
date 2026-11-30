package pe.fincore.api_gateway.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.function.RequestPredicate;
import org.springframework.web.servlet.function.RequestPredicates;
import org.springframework.web.servlet.function.RouterFunction;
import org.springframework.web.servlet.function.ServerResponse;

import static org.springframework.cloud.gateway.server.mvc.filter.LoadBalancerFilterFunctions.lb;
import static org.springframework.cloud.gateway.server.mvc.handler.GatewayRouterFunctions.route;
import static org.springframework.cloud.gateway.server.mvc.handler.HandlerFunctions.http;

/**
 * Cada ruta apunta a un NOMBRE de servicio. El filtro lb() le pregunta a Eureka
 * en qué dirección está ese servicio en este momento.
 */
@Configuration
public class RutasConfig {

    static final String SERVICIO_AUTH = "auth-service";
    static final String SERVICIO_CLIENTES = "customer-service";
    static final String SERVICIO_CUENTAS = "account-service";
    static final String SERVICIO_DINERO = "transaction-service";
    static final String SERVICIO_AUDITORIA = "audit-service";
    static final String SERVICIO_NOTIFICACIONES = "notification-service";

    /** Solo el login de auth-service se expone hacia afuera; el resto de sus rutas es interno. */
    @Bean
    RouterFunction<ServerResponse> rutaLogin() {
        return route("auth-login")
                .POST("/auth/login", http())
                .filter(lb(SERVICIO_AUTH))
                .build();
    }

    @Bean
    RouterFunction<ServerResponse> rutaClientes() {
        return route("clientes")
                .route(RequestPredicates.path("/clientes").or(RequestPredicates.path("/clientes/**")), http())
                .filter(lb(SERVICIO_CLIENTES))
                .build();
    }

    @Bean
    RouterFunction<ServerResponse> rutaCuentas() {
        return route("cuentas")
                .route(RequestPredicates.path("/cuentas").or(RequestPredicates.path("/cuentas/**")), http())
                .filter(lb(SERVICIO_CUENTAS))
                .build();
    }

    @Bean
    RouterFunction<ServerResponse> rutaDinero() {
        RequestPredicate dinero = RequestPredicates.path("/transferencias/**")
                .or(RequestPredicates.path("/depositos/**"))
                .or(RequestPredicates.path("/retiros/**"))
                .or(RequestPredicates.path("/saldos/**"))
                .or(RequestPredicates.path("/cotizaciones/**"))
                .or(RequestPredicates.path("/conversiones/**"))
                .or(RequestPredicates.path("/transferencias-interbancarias/**"))
                .or(RequestPredicates.path("/conciliaciones/**"));
        return route("dinero")
                .route(dinero, http())
                .filter(lb(SERVICIO_DINERO))
                .build();
    }

    /** Solo la consulta de auditoría sale hacia afuera; el punto /eventos es interno y no se expone. */
    @Bean
    RouterFunction<ServerResponse> rutaAuditoria() {
        return route("auditoria")
                .route(RequestPredicates.path("/auditoria").or(RequestPredicates.path("/auditoria/**")), http())
                .filter(lb(SERVICIO_AUDITORIA))
                .build();
    }

    @Bean
    RouterFunction<ServerResponse> rutaNotificaciones() {
        return route("notificaciones")
                .route(RequestPredicates.path("/notificaciones").or(RequestPredicates.path("/notificaciones/**")), http())
                .filter(lb(SERVICIO_NOTIFICACIONES))
                .build();
    }
}
