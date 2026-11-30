package pe.fincore.transaction_service.infrastructure.controllers;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.UUID;

/** Quién está haciendo la solicitud: el identificador (sub) del token ya verificado. */
final class UsuarioActual {

    private UsuarioActual() {
    }

    static UUID id() {
        Authentication autenticacion = SecurityContextHolder.getContext().getAuthentication();
        if (autenticacion instanceof JwtAuthenticationToken jwt) {
            try {
                return UUID.fromString(jwt.getToken().getSubject());
            } catch (RuntimeException e) {
                // cae al error de abajo
            }
        }
        throw new IllegalStateException("No se pudo identificar al usuario de la solicitud");
    }
}
