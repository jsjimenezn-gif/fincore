package pe.fincore.auth_service.infrastructure.security;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import pe.fincore.auth_service.domain.model.Rol;
import pe.fincore.auth_service.domain.model.TokenAcceso;
import pe.fincore.auth_service.domain.model.Usuario;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPublicKey;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class JwtEmisorTokenTest {

    private static final String EMISOR = "https://auth.fincore.pe";
    private static final Duration VIGENCIA = Duration.ofMinutes(15);

    private KeyPair par;
    private RSAKey clave;
    private JwtEmisorToken emisor;
    private NimbusJwtDecoder decoder;
    private Usuario usuario;
    private UUID customerId;

    private static KeyPair generarPar() throws Exception {
        KeyPairGenerator generador = KeyPairGenerator.getInstance("RSA");
        generador.initialize(2048);
        return generador.generateKeyPair();
    }

    @BeforeEach
    void preparar() throws Exception {
        par = generarPar();
        clave = new RSAKey.Builder((RSAPublicKey) par.getPublic())
                .privateKey(par.getPrivate())
                .keyIDFromThumbprint()
                .build();
        JwtEncoder encoder = new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(clave)));
        emisor = new JwtEmisorToken(encoder, clave.getKeyID(), EMISOR, VIGENCIA);
        decoder = NimbusJwtDecoder.withPublicKey((RSAPublicKey) par.getPublic()).build();
        customerId = UUID.randomUUID();
        usuario = Usuario.crear("jperez", "hash-secreto", Set.of(Rol.CLIENTE, Rol.AUDITOR), customerId);
    }

    private Instant ahora() {
        return Instant.now().truncatedTo(ChronoUnit.SECONDS);
    }

    @Test
    void elTokenSeFirmaConRS256YSeVerificaConLaClavePublica() {
        TokenAcceso token = emisor.emitir(usuario, ahora());

        Jwt jwt = decoder.decode(token.valor());

        assertEquals("RS256", jwt.getHeaders().get("alg"));
        assertEquals(clave.getKeyID(), jwt.getHeaders().get("kid"));
    }

    @Test
    void contieneIdentidadRolesYEmisor() {
        Jwt jwt = decoder.decode(emisor.emitir(usuario, ahora()).valor());

        assertEquals(usuario.id().toString(), jwt.getSubject());
        assertEquals("jperez", jwt.getClaimAsString("username"));
        assertEquals(List.of("AUDITOR", "CLIENTE"), jwt.getClaimAsStringList("roles"));
        assertEquals(customerId.toString(), jwt.getClaimAsString("customer_id"));
        assertEquals(EMISOR, jwt.getIssuer().toString());
    }

    @Test
    void expiraQuinceMinutosDespuesDeEmitirse() {
        Instant ahora = ahora();

        TokenAcceso token = emisor.emitir(usuario, ahora);
        Jwt jwt = decoder.decode(token.valor());

        assertEquals(ahora.plus(VIGENCIA), token.expiraEn());
        assertEquals(ahora.plus(VIGENCIA), jwt.getExpiresAt());
    }

    @Test
    void cadaTokenTieneUnIdentificadorUnico() {
        Instant ahora = ahora();

        Jwt primero = decoder.decode(emisor.emitir(usuario, ahora).valor());
        Jwt segundo = decoder.decode(emisor.emitir(usuario, ahora).valor());

        assertNotEquals(primero.getId(), segundo.getId());
    }

    @Test
    void unTokenNoSeVerificaConLaClavePublicaDeOtroEmisor() throws Exception {
        TokenAcceso token = emisor.emitir(usuario, ahora());
        NimbusJwtDecoder otroDecoder = NimbusJwtDecoder
                .withPublicKey((RSAPublicKey) generarPar().getPublic()).build();

        assertThrows(JwtException.class, () -> otroDecoder.decode(token.valor()));
    }

    @Test
    void elTokenNoLlevaElHashDeLaContrasena() {
        TokenAcceso token = emisor.emitir(usuario, ahora());
        Jwt jwt = decoder.decode(token.valor());

        assertFalse(jwt.getClaims().toString().contains("hash-secreto"));
    }
}
