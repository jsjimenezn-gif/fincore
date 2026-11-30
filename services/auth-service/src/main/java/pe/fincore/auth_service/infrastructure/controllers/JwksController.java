package pe.fincore.auth_service.infrastructure.controllers;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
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

    private final RSAKey claveJwt;

    public JwksController(RSAKey claveJwt) {
        this.claveJwt = claveJwt;
    }

    @GetMapping(value = "/auth/.well-known/jwks.json", produces = MediaType.APPLICATION_JSON_VALUE)
    public String claves() {
        return new JWKSet(claveJwt.toPublicJWK()).toString();
    }
}
