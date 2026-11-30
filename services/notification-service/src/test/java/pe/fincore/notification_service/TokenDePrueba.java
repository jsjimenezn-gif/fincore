package pe.fincore.notification_service;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.sun.net.httpserver.HttpServer;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Ayuda para las pruebas: hace de «auth-service falso». Publica una lista de claves públicas en un
 * servidor local y fabrica tokens firmados con la clave correspondiente (o con otra, para falsificarlos).
 */
public final class TokenDePrueba {

    public static final String EMISOR = "https://auth.fincore.pe";

    private static final RSAKey CLAVE = generarClave();
    private static final RSAKey OTRA_CLAVE = generarClave();
    private static final HttpServer SERVIDOR_JWKS = iniciarServidorDeClaves();

    private TokenDePrueba() {
    }

    public static String urlJwks() {
        return "http://localhost:" + SERVIDOR_JWKS.getAddress().getPort() + "/jwks.json";
    }

    public static String tokenValido(String... roles) {
        return emitir(CLAVE, Instant.now().plusSeconds(600), roles);
    }

    public static String tokenFalsificado(String... roles) {
        return emitir(OTRA_CLAVE, Instant.now().plusSeconds(600), roles);
    }

    private static String emitir(RSAKey clave, Instant expiraEn, String... roles) {
        JwtEncoder encoder = new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(clave)));
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(EMISOR)
                .subject(UUID.randomUUID().toString())
                .issuedAt(expiraEn.minusSeconds(600))
                .expiresAt(expiraEn)
                .claim("roles", List.of(roles))
                .build();
        JwsHeader cabecera = JwsHeader.with(SignatureAlgorithm.RS256).keyId(clave.getKeyID()).build();
        return encoder.encode(JwtEncoderParameters.from(cabecera, claims)).getTokenValue();
    }

    private static RSAKey generarClave() {
        try {
            KeyPairGenerator generador = KeyPairGenerator.getInstance("RSA");
            generador.initialize(2048);
            KeyPair par = generador.generateKeyPair();
            return new RSAKey.Builder((RSAPublicKey) par.getPublic())
                    .privateKey(par.getPrivate())
                    .keyIDFromThumbprint()
                    .build();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static HttpServer iniciarServidorDeClaves() {
        try {
            HttpServer servidor = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            servidor.createContext("/jwks.json", intercambio -> {
                byte[] bytes = new JWKSet(CLAVE.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);
                intercambio.getResponseHeaders().add("Content-Type", "application/json");
                intercambio.sendResponseHeaders(200, bytes.length);
                try (OutputStream salida = intercambio.getResponseBody()) {
                    salida.write(bytes);
                }
            });
            servidor.start();
            return servidor;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
