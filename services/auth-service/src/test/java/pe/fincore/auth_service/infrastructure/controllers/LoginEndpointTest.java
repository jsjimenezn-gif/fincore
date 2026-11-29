package pe.fincore.auth_service.infrastructure.controllers;

import com.nimbusds.jose.jwk.RSAKey;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import pe.fincore.auth_service.TestcontainersConfiguration;
import pe.fincore.auth_service.domain.model.Rol;
import pe.fincore.auth_service.domain.model.Usuario;
import pe.fincore.auth_service.domain.ports.PasswordHasher;
import pe.fincore.auth_service.domain.ports.UsuarioRepository;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "fincore.security.bcrypt-costo=4")
class LoginEndpointTest {

    private static final String CLAVE = "Clave-123";
    private static final Pattern TOKEN = Pattern.compile("\"accessToken\"\\s*:\\s*\"([^\"]+)\"");

    private final HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();

    @Value("${local.server.port}")
    private int puerto;
    @Autowired
    private UsuarioRepository repositorio;
    @Autowired
    private PasswordHasher hasher;
    @Autowired
    private RSAKey claveJwt;

    private Usuario crearUsuario() {
        String username = "u-" + UUID.randomUUID().toString().substring(0, 8);
        Usuario usuario = Usuario.crear(username, hasher.hashear(CLAVE), Set.of(Rol.CLIENTE), null);
        repositorio.guardar(usuario);
        return usuario;
    }

    private HttpResponse<String> login(String username, String password) throws Exception {
        String json = "{\"username\":\"%s\",\"password\":\"%s\"}".formatted(username, password);
        HttpRequest solicitud = HttpRequest.newBuilder(URI.create("http://localhost:" + puerto + "/auth/login"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .build();
        return http.send(solicitud, HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> get(String ruta) throws Exception {
        HttpRequest solicitud = HttpRequest.newBuilder(URI.create("http://localhost:" + puerto + ruta)).GET().build();
        return http.send(solicitud, HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void unLoginCorrectoDevuelve200YUnTokenValido() throws Exception {
        Usuario usuario = crearUsuario();

        HttpResponse<String> respuesta = login(usuario.username(), CLAVE);

        assertEquals(200, respuesta.statusCode());
        assertTrue(respuesta.body().contains("\"tokenType\":\"Bearer\""));
        Matcher matcher = TOKEN.matcher(respuesta.body());
        assertTrue(matcher.find());
        Jwt jwt = NimbusJwtDecoder.withPublicKey(claveJwt.toRSAPublicKey()).build().decode(matcher.group(1));
        assertEquals(usuario.id().toString(), jwt.getSubject());
    }

    @Test
    void claveIncorrectaYUsuarioInexistenteDanLaMismaRespuesta401() throws Exception {
        Usuario usuario = crearUsuario();

        HttpResponse<String> claveMala = login(usuario.username(), "mala");
        HttpResponse<String> fantasma = login("no-existe-" + UUID.randomUUID().toString().substring(0, 8), "mala");

        assertEquals(401, claveMala.statusCode());
        assertEquals(401, fantasma.statusCode());
        assertEquals(claveMala.body(), fantasma.body());
    }

    @Test
    void despuesDeCincoFallosLaCuentaQuedaBloqueadaConRetryAfter() throws Exception {
        Usuario usuario = crearUsuario();
        for (int i = 0; i < 5; i++) {
            assertEquals(401, login(usuario.username(), "mala").statusCode());
        }

        HttpResponse<String> respuesta = login(usuario.username(), CLAVE);

        assertEquals(429, respuesta.statusCode());
        assertTrue(respuesta.headers().firstValue("Retry-After").isPresent());
        assertTrue(respuesta.body().contains("bloqueadoHasta"));
    }

    @Test
    void unaSolicitudInvalidaDevuelve400SinRepetirLaClave() throws Exception {
        HttpResponse<String> respuesta = login("", "clave-secreta-que-no-debe-aparecer");

        assertEquals(400, respuesta.statusCode());
        assertTrue(respuesta.body().contains("username"));
        assertFalse(respuesta.body().contains("clave-secreta-que-no-debe-aparecer"));
    }

    @Test
    void unEndpointProtegidoSinTokenDevuelve401() throws Exception {
        assertEquals(401, get("/cualquier-cosa").statusCode());
    }

    @Test
    void elEstadoDeSaludEsPublico() throws Exception {
        assertEquals(200, get("/actuator/health").statusCode());
    }
}
