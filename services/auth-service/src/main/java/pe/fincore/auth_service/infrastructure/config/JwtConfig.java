package pe.fincore.auth_service.infrastructure.config;

import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import pe.fincore.auth_service.domain.ports.EmisorToken;
import pe.fincore.auth_service.infrastructure.security.ClavesRsa;
import pe.fincore.auth_service.infrastructure.security.JwtEmisorToken;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

@Configuration
public class JwtConfig {

    private static final Logger LOG = LoggerFactory.getLogger(JwtConfig.class);

    /**
     * La clave de firma viene de «fincore.jwt.clave-privada» (variable FINCORE_JWT_CLAVE_PRIVADA, texto PEM PKCS#8).
     * Así todas las réplicas firman con la MISMA clave y los tokens siguen valiendo tras un reinicio.
     * En Azure el texto se guarda en Key Vault. Solo si se permite expresamente (perfil «dev» y pruebas) se genera
     * una clave temporal; en cualquier otro caso el servicio se niega a arrancar.
     */
    @Bean
    RSAKey claveJwt(@Value("${fincore.jwt.clave-privada:}") String clavePrivadaPem,
                    @Value("${fincore.jwt.clave-temporal-permitida:false}") boolean temporalPermitida) {
        return elegirClave(clavePrivadaPem, temporalPermitida);
    }

    static RSAKey elegirClave(String clavePrivadaPem, boolean temporalPermitida) {
        if (clavePrivadaPem != null && !clavePrivadaPem.isBlank()) {
            return ClavesRsa.desdeClavePrivadaPem(clavePrivadaPem);
        }
        if (!temporalPermitida) {
            throw new IllegalStateException("Falta la clave de firma de tokens: configura FINCORE_JWT_CLAVE_PRIVADA "
                    + "(o activa el perfil «dev» para usar una clave temporal)");
        }
        LOG.warn("Se usa una clave de firma TEMPORAL: los tokens dejarán de valer al reiniciar. Solo para desarrollo.");
        return ClavesRsa.temporal();
    }

    /**
     * Claves públicas que se publican en el JWKS: la actual y, durante una rotación, la anterior
     * («fincore.jwt.clave-publica-anterior»), para que los tokens ya emitidos sigan valiendo hasta que venzan.
     */
    @Bean
    JWKSet clavesPublicas(RSAKey claveJwt, @Value("${fincore.jwt.clave-publica-anterior:}") String anteriorPem) {
        return juntarClavesPublicas(claveJwt, anteriorPem);
    }

    static JWKSet juntarClavesPublicas(RSAKey actual, String anteriorPem) {
        List<JWK> claves = new ArrayList<>();
        claves.add(actual.toPublicJWK());
        if (anteriorPem != null && !anteriorPem.isBlank()) {
            RSAKey anterior = ClavesRsa.desdeClavePublicaPem(anteriorPem);
            if (!anterior.getKeyID().equals(actual.getKeyID())) {
                claves.add(anterior);
            }
        }
        return new JWKSet(claves);
    }

    @Bean
    JwtEncoder jwtEncoder(RSAKey claveJwt) {
        return new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(claveJwt)));
    }

    @Bean
    EmisorToken emisorToken(JwtEncoder jwtEncoder, RSAKey claveJwt,
                            @Value("${fincore.jwt.issuer:https://auth.fincore.pe}") String emisor,
                            @Value("${fincore.jwt.vigencia:PT15M}") Duration vigencia) {
        return new JwtEmisorToken(jwtEncoder, claveJwt.getKeyID(), emisor, vigencia);
    }
}
