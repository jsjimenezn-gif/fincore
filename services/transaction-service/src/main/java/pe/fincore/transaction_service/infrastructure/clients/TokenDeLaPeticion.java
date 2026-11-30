package pe.fincore.transaction_service.infrastructure.clients;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/** Obtiene el pase (token) de la persona que está haciendo la solicitud actual, para reenviarlo. */
public final class TokenDeLaPeticion {

    private TokenDeLaPeticion() {
    }

    public static String actual() {
        Authentication autenticacion = SecurityContextHolder.getContext().getAuthentication();
        if (autenticacion instanceof JwtAuthenticationToken jwt) {
            return jwt.getToken().getTokenValue();
        }
        return null;
    }
}
