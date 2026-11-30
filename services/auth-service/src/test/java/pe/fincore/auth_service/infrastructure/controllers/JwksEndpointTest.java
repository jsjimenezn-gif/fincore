package pe.fincore.auth_service.infrastructure.controllers;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import pe.fincore.auth_service.TestcontainersConfiguration;
import pe.fincore.auth_service.application.usecases.IniciarSesionUseCase;
import pe.fincore.auth_service.application.usecases.IniciarSesionUseCase.Comando;
import pe.fincore.auth_service.domain.model.Rol;
import pe.fincore.auth_service.domain.model.TokenAcceso;
import pe.fincore.auth_service.domain.model.Usuario;
import pe.fincore.auth_service.domain.ports.PasswordHasher;
import pe.fincore.auth_service.domain.ports.UsuarioRepository;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "fincore.security.bcrypt-costo=4")
class JwksEndpointTest {

    private final HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();

    @Value("${local.server.port}")
    private int puerto;
    @Autowired
    private IniciarSesionUseCase iniciarSesion;
    @Autowired
    private UsuarioRepository repositorio;
    @Autowired
    private PasswordHasher hasher;

    private String urlJwks() {
        return "http://localhost:" + puerto + "/auth/.well-known/jwks.json";
    }

    @Test
    void publicaLaClavePublicaSinPedirTokenYSinDatosPrivados() throws Exception {
        HttpRequest solicitud = HttpRequest.newBuilder(URI.create(urlJwks())).GET().build();

        HttpResponse<String> respuesta = http.send(solicitud, HttpResponse.BodyHandlers.ofString());

        assertEquals(200, respuesta.statusCode());
        assertTrue(respuesta.body().contains("\"keys\""));
        assertTrue(respuesta.body().contains("\"kty\":\"RSA\""));
        // «d» es el componente privado de una clave RSA: nunca debe publicarse.
        assertFalse(respuesta.body().contains("\"d\":"));
    }

    @Test
    void unTokenEmitidoEnElLoginSeVerificaConLasClavesPublicadas() {
        String username = "u-" + UUID.randomUUID().toString().substring(0, 8);
        Usuario usuario = Usuario.crear(username, hasher.hashear("Clave-123"), Set.of(Rol.OPERADOR), null);
        repositorio.guardar(usuario);
        TokenAcceso token = iniciarSesion.ejecutar(new Comando(username, "Clave-123"));

        // Así lo hará el gateway: descargar las claves publicadas y verificar la firma.
        Jwt jwt = NimbusJwtDecoder.withJwkSetUri(urlJwks()).build().decode(token.valor());

        assertEquals(usuario.id().toString(), jwt.getSubject());
    }
}
