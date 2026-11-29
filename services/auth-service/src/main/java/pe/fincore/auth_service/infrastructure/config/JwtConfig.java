package pe.fincore.auth_service.infrastructure.config;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import pe.fincore.auth_service.domain.ports.EmisorToken;
import pe.fincore.auth_service.infrastructure.security.JwtEmisorToken;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPublicKey;
import java.time.Duration;

@Configuration
public class JwtConfig {

    /**
     * Solo para desarrollo: genera un par de claves nuevo en cada arranque, por lo que los
     * tokens dejan de ser válidos al reiniciar. En Azure la clave vendrá de Key Vault.
     */
    @Bean
    RSAKey claveJwt() throws Exception {
        KeyPairGenerator generador = KeyPairGenerator.getInstance("RSA");
        generador.initialize(2048);
        KeyPair par = generador.generateKeyPair();
        return new RSAKey.Builder((RSAPublicKey) par.getPublic())
                .privateKey(par.getPrivate())
                .keyIDFromThumbprint()
                .build();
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
