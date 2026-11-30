package pe.fincore.api_gateway;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Levanta el gateway de verdad y, en lugar de auth-service y customer-service, dos servidores
 * falsos muy simples. Así se comprueba qué deja pasar el gateway y qué no.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class GatewayRutasTest {

    private static final String EMISOR = "https://auth.fincore.pe";
    private static final RSAKey CLAVE = generarClave();
    private static final RSAKey OTRA_CLAVE = generarClave();
    private static final HttpServer AUTH_FALSO = crearServidorDeAuth();
    private static final HttpServer CLIENTES_FALSO = crearServidorDeClientes();
    private static final HttpServer CUENTAS_FALSO = crearServidorDeCuentas();
    private static final HttpServer DINERO_FALSO = crearServidorDeDinero();
    private static final HttpServer SECUNDARIOS_FALSO = crearServidorDeAuditoriaYNotificaciones();

    private final HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();

    @Value("${local.server.port}")
    private int puerto;

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registro) {
        String auth = "http://localhost:" + AUTH_FALSO.getAddress().getPort();
        // El «directorio» de las pruebas: nombre de servicio -> dirección de los servidores falsos.
        registro.add("spring.cloud.discovery.client.simple.instances.auth-service[0].uri", () -> auth);
        registro.add("spring.cloud.discovery.client.simple.instances.customer-service[0].uri",
                () -> "http://localhost:" + CLIENTES_FALSO.getAddress().getPort());
        registro.add("spring.cloud.discovery.client.simple.instances.account-service[0].uri",
                () -> "http://localhost:" + CUENTAS_FALSO.getAddress().getPort());
        registro.add("spring.cloud.discovery.client.simple.instances.transaction-service[0].uri",
                () -> "http://localhost:" + DINERO_FALSO.getAddress().getPort());
        registro.add("spring.cloud.discovery.client.simple.instances.audit-service[0].uri",
                () -> "http://localhost:" + SECUNDARIOS_FALSO.getAddress().getPort());
        registro.add("spring.cloud.discovery.client.simple.instances.notification-service[0].uri",
                () -> "http://localhost:" + SECUNDARIOS_FALSO.getAddress().getPort());
        registro.add("fincore.seguridad.jwks-uri", () -> auth + "/auth/.well-known/jwks.json");
        registro.add("fincore.seguridad.emisor", () -> EMISOR);
    }

    @AfterAll
    static void detenerServidoresFalsos() {
        AUTH_FALSO.stop(0);
        CLIENTES_FALSO.stop(0);
        CUENTAS_FALSO.stop(0);
        DINERO_FALSO.stop(0);
        SECUNDARIOS_FALSO.stop(0);
    }

    // ---------- servidores falsos ----------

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

    private static HttpServer crearServidorDeAuth() {
        try {
            HttpServer servidor = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            servidor.createContext("/auth/login", intercambio -> responder(intercambio, 200, "{\"accessToken\":\"falso\"}"));
            servidor.createContext("/auth/.well-known/jwks.json", intercambio ->
                    responder(intercambio, 200, new JWKSet(CLAVE.toPublicJWK()).toString()));
            servidor.start();
            return servidor;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static HttpServer crearServidorDeClientes() {
        try {
            HttpServer servidor = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            servidor.createContext("/clientes", intercambio -> {
                String autorizacion = intercambio.getRequestHeaders().getFirst("Authorization");
                responder(intercambio, 200, "{\"ok\":true,\"authorization\":\"" + autorizacion + "\"}");
            });
            servidor.start();
            return servidor;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static HttpServer crearServidorDeCuentas() {
        try {
            HttpServer servidor = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            servidor.createContext("/cuentas", intercambio -> responder(intercambio, 200, "{\"cuentas\":true}"));
            servidor.start();
            return servidor;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static HttpServer crearServidorDeDinero() {
        try {
            HttpServer servidor = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            for (String ruta : new String[]{"/transferencias", "/depositos", "/retiros", "/saldos", "/cotizaciones", "/conversiones", "/conciliaciones", "/transferencias-interbancarias"}) {
                servidor.createContext(ruta, intercambio -> responder(intercambio, 200, "{\"dinero\":true}"));
            }
            servidor.start();
            return servidor;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static HttpServer crearServidorDeAuditoriaYNotificaciones() {
        try {
            HttpServer servidor = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            servidor.createContext("/auditoria", intercambio -> responder(intercambio, 200, "{\"auditoria\":true}"));
            servidor.createContext("/notificaciones", intercambio -> responder(intercambio, 200, "{\"notificaciones\":true}"));
            servidor.start();
            return servidor;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void responder(HttpExchange intercambio, int estado, String cuerpo) throws IOException {
        byte[] bytes = cuerpo.getBytes(StandardCharsets.UTF_8);
        intercambio.getResponseHeaders().add("Content-Type", "application/json");
        intercambio.sendResponseHeaders(estado, bytes.length);
        try (OutputStream salida = intercambio.getResponseBody()) {
            salida.write(bytes);
        }
    }

    // ---------- ayudas de las pruebas ----------

    private String token(RSAKey clave, String emisor, Instant expiraEn, String... roles) {
        JwtEncoder encoder = new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(clave)));
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(emisor)
                .subject(UUID.randomUUID().toString())
                .issuedAt(expiraEn.minusSeconds(600))
                .expiresAt(expiraEn)
                .claim("roles", List.of(roles))
                .build();
        JwsHeader cabecera = JwsHeader.with(SignatureAlgorithm.RS256).keyId(clave.getKeyID()).build();
        return encoder.encode(JwtEncoderParameters.from(cabecera, claims)).getTokenValue();
    }

    private String tokenValido(String... roles) {
        return token(CLAVE, EMISOR, Instant.now().plusSeconds(600), roles);
    }

    private HttpResponse<String> pedir(String metodo, String ruta, String token) throws Exception {
        HttpRequest.Builder solicitud = HttpRequest.newBuilder(URI.create("http://localhost:" + puerto + ruta))
                .header("Content-Type", "application/json");
        if (token != null) {
            solicitud.header("Authorization", "Bearer " + token);
        }
        solicitud.method(metodo, "POST".equals(metodo)
                ? HttpRequest.BodyPublishers.ofString("{}")
                : HttpRequest.BodyPublishers.noBody());
        return http.send(solicitud.build(), HttpResponse.BodyHandlers.ofString());
    }

    // ---------- pruebas ----------

    @Test
    void elLoginSeReenviaAlServicioDeAutenticacionSinPedirToken() throws Exception {
        HttpResponse<String> respuesta = pedir("POST", "/auth/login", null);

        assertEquals(200, respuesta.statusCode());
        assertTrue(respuesta.body().contains("accessToken"));
    }

    @Test
    void unaPeticionSinTokenAClientesDevuelve401() throws Exception {
        assertEquals(401, pedir("GET", "/clientes/por-documento?tipo=DNI&numero=45678912", null).statusCode());
    }

    @Test
    void unOperadorConTokenValidoLlegaAlServicioDeClientes() throws Exception {
        HttpResponse<String> respuesta = pedir("GET", "/clientes/por-documento?tipo=DNI&numero=45678912",
                tokenValido("OPERADOR"));

        assertEquals(200, respuesta.statusCode());
        assertTrue(respuesta.body().contains("\"ok\":true"));
    }

    @Test
    void elGatewayReenviaElTokenAlServicioDestino() throws Exception {
        String token = tokenValido("OPERADOR");

        HttpResponse<String> respuesta = pedir("GET", "/clientes", token);

        assertEquals(200, respuesta.statusCode());
        assertTrue(respuesta.body().contains(token));
    }

    @Test
    void unUsuarioConRolClienteNoPuedeGestionarClientes() throws Exception {
        assertEquals(403, pedir("GET", "/clientes", tokenValido("CLIENTE")).statusCode());
    }

    @Test
    void unTokenExpiradoDevuelve401() throws Exception {
        String vencido = token(CLAVE, EMISOR, Instant.now().minusSeconds(3600), "OPERADOR");

        assertEquals(401, pedir("GET", "/clientes", vencido).statusCode());
    }

    @Test
    void unTokenFirmadoConOtraClaveDevuelve401() throws Exception {
        String falsificado = token(OTRA_CLAVE, EMISOR, Instant.now().plusSeconds(600), "OPERADOR");

        assertEquals(401, pedir("GET", "/clientes", falsificado).statusCode());
    }

    @Test
    void unTokenDeOtroEmisorDevuelve401() throws Exception {
        String deOtroEmisor = token(CLAVE, "https://otro.emisor.pe", Instant.now().plusSeconds(600), "OPERADOR");

        assertEquals(401, pedir("GET", "/clientes", deOtroEmisor).statusCode());
    }

    @Test
    void otrasRutasDelServicioDeAutenticacionNoSeExponenAfuera() throws Exception {
        assertEquals(401, pedir("GET", "/auth/.well-known/jwks.json", null).statusCode());
    }

    @Test
    void unaRutaInexistenteDevuelve403AunConTokenValido() throws Exception {
        assertEquals(403, pedir("GET", "/ruta-que-no-existe", tokenValido("OPERADOR")).statusCode());
    }

    @Test
    void elEstadoDeSaludEsPublico() throws Exception {
        assertEquals(200, pedir("GET", "/actuator/health", null).statusCode());
    }

    @Test
    void unOperadorLlegaAlServicioDeCuentas() throws Exception {
        HttpResponse<String> respuesta = pedir("GET", "/cuentas/por-numero?numero=000000000001", tokenValido("OPERADOR"));

        assertEquals(200, respuesta.statusCode());
        assertTrue(respuesta.body().contains("\"cuentas\":true"));
    }

    @Test
    void unUsuarioConRolClienteNoPuedeGestionarCuentas() throws Exception {
        assertEquals(403, pedir("GET", "/cuentas", tokenValido("CLIENTE")).statusCode());
    }

    @Test
    void unaPeticionSinTokenACuentasDevuelve401() throws Exception {
        assertEquals(401, pedir("GET", "/cuentas", null).statusCode());
    }

    @Test
    void unOperadorLlegaAlServicioDeDinero() throws Exception {
        HttpResponse<String> respuesta = pedir("GET", "/saldos/abc", tokenValido("OPERADOR"));

        assertEquals(200, respuesta.statusCode());
        assertTrue(respuesta.body().contains("\"dinero\":true"));
    }

    @Test
    void unUsuarioConRolClienteNoPuedeMoverDinero() throws Exception {
        assertEquals(403, pedir("POST", "/depositos", tokenValido("CLIENTE")).statusCode());
    }

    @Test
    void unaPeticionSinTokenAlServicioDeDineroDevuelve401() throws Exception {
        assertEquals(401, pedir("POST", "/transferencias", null).statusCode());
    }

    @Test
    void unAuditorLlegaAlServicioDeAuditoria() throws Exception {
        HttpResponse<String> respuesta = pedir("GET", "/auditoria?cuentaId=abc", tokenValido("AUDITOR"));

        assertEquals(200, respuesta.statusCode());
        assertTrue(respuesta.body().contains("\"auditoria\":true"));
    }

    @Test
    void unOperadorNoPuedeConsultarLaAuditoria() throws Exception {
        assertEquals(403, pedir("GET", "/auditoria", tokenValido("OPERADOR")).statusCode());
    }

    @Test
    void unaPeticionSinTokenALaAuditoriaDevuelve401() throws Exception {
        assertEquals(401, pedir("GET", "/auditoria", null).statusCode());
    }

    @Test
    void elPuntoInternoDeEventosNoSeExponeAfuera() throws Exception {
        assertEquals(401, pedir("POST", "/eventos", null).statusCode());
        assertEquals(403, pedir("POST", "/eventos", tokenValido("OPERADOR")).statusCode());
    }

    @Test
    void unOperadorLlegaAlServicioDeNotificaciones() throws Exception {
        HttpResponse<String> respuesta = pedir("GET", "/notificaciones?clienteId=abc", tokenValido("OPERADOR"));

        assertEquals(200, respuesta.statusCode());
        assertTrue(respuesta.body().contains("\"notificaciones\":true"));
    }

    @Test
    void unUsuarioConRolClienteNoVeNotificaciones() throws Exception {
        assertEquals(403, pedir("GET", "/notificaciones?clienteId=abc", tokenValido("CLIENTE")).statusCode());
    }

    @Test
    void unOperadorLlegaALasCotizaciones() throws Exception {
        HttpResponse<String> respuesta = pedir("POST", "/cotizaciones", tokenValido("OPERADOR"));

        assertEquals(200, respuesta.statusCode());
        assertTrue(respuesta.body().contains("\"dinero\":true"));
    }

    @Test
    void unUsuarioConRolClienteNoPuedeConvertirMoneda() throws Exception {
        assertEquals(403, pedir("POST", "/conversiones", tokenValido("CLIENTE")).statusCode());
    }

    @Test
    void unOperadorLlegaALaConciliacion() throws Exception {
        HttpResponse<String> respuesta = pedir("GET", "/conciliaciones/interbancarias?fecha=2026-11-30", tokenValido("OPERADOR"));

        assertEquals(200, respuesta.statusCode());
        assertTrue(respuesta.body().contains("\"dinero\":true"));
    }

    @Test
    void unUsuarioConRolClienteNoPuedeTransferirAOtroBanco() throws Exception {
        assertEquals(403, pedir("POST", "/transferencias-interbancarias", tokenValido("CLIENTE")).statusCode());
    }
}
