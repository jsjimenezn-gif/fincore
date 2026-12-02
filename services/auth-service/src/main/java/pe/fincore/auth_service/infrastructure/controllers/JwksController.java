package pe.fincore.auth_service.infrastructure.controllers;

import com.nimbusds.jose.jwk.JWKSet;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Publica SOLO la parte pública de la clave de firma. Con ella, cualquier servicio
 * (por ejemplo el gateway) puede comprobar que un token lo emitió auth-service,
 * sin poder fabricar tokens propios.
 */
@RestController
public class JwksController {

    private final JWKSet clavesPublicas;

    public JwksController(JWKSet clavesPublicas) {
        this.clavesPublicas = clavesPublicas;
    }

    /** La clave actual y, durante una rotación, la anterior. Nunca la parte privada. */
    @GetMapping(value = "/auth/.well-known/jwks.json", produces = MediaType.APPLICATION_JSON_VALUE)
    public String claves() {
        return clavesPublicas.toPublicJWKSet().toString();
    }
}
