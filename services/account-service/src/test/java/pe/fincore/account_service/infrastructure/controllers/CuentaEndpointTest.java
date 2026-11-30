package pe.fincore.account_service.infrastructure.controllers;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import pe.fincore.account_service.ClientesDePrueba;
import pe.fincore.account_service.TestcontainersConfiguration;
import pe.fincore.account_service.TokenDePrueba;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Import({TestcontainersConfiguration.class, ClientesDePrueba.class})
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class CuentaEndpointTest {

    private static final Pattern NUMERO = Pattern.compile("\"numeroCuenta\"\\s*:\\s*\"(\\d{12})\"");

    private final HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();

    @Value("${local.server.port}")
    private int puerto;

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registro) {
        registro.add("fincore.seguridad.jwks-uri", TokenDePrueba::urlJwks);
        registro.add("fincore.seguridad.emisor", () -> TokenDePrueba.EMISOR);
    }

    private String apertura(UUID cliente, String tipo, String moneda) {
        return "{\"clienteId\":\"%s\",\"tipo\":\"%s\",\"moneda\":\"%s\"}".formatted(cliente, tipo, moneda);
    }

    private HttpResponse<String> enviar(String metodo, String ruta, String cuerpo, String token) throws Exception {
        HttpRequest.BodyPublisher contenido = cuerpo == null
                ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(cuerpo);
        HttpRequest.Builder solicitud = HttpRequest.newBuilder(URI.create("http://localhost:" + puerto + ruta))
                .header("Content-Type", "application/json")
                .method(metodo, contenido);
        if (token != null) {
            solicitud.header("Authorization", "Bearer " + token);
        }
        return http.send(solicitud.build(), HttpResponse.BodyHandlers.ofString());
    }

    /** Las llamadas «normales» se hacen como un operador con pase válido. */
    private HttpResponse<String> enviar(String metodo, String ruta, String cuerpo) throws Exception {
        return enviar(metodo, ruta, cuerpo, TokenDePrueba.tokenValido("OPERADOR"));
    }

    private String abrirCuenta() throws Exception {
        HttpResponse<String> respuesta = enviar("POST", "/cuentas",
                apertura(ClientesDePrueba.CLIENTE_ACTIVO, "AHORRO", "PEN"));
        assertEquals(201, respuesta.statusCode());
        return respuesta.headers().firstValue("Location").orElseThrow();
    }

    @Test
    void abrirDevuelve201ConLocationYUnaCuentaActivaConSuCci() throws Exception {
        HttpResponse<String> respuesta = enviar("POST", "/cuentas",
                apertura(ClientesDePrueba.CLIENTE_ACTIVO, "AHORRO", "PEN"));

        assertEquals(201, respuesta.statusCode());
        assertTrue(respuesta.headers().firstValue("Location").orElseThrow().startsWith("/cuentas/"));
        assertTrue(respuesta.body().contains("\"estado\":\"ACTIVA\""));
        assertTrue(respuesta.body().contains("\"moneda\":\"PEN\""));
        assertTrue(Pattern.compile("\"cci\"\\s*:\\s*\"999001\\d{14}\"").matcher(respuesta.body()).find());
    }

    @Test
    void consultarPorIdDevuelve200() throws Exception {
        String ubicacion = abrirCuenta();

        assertEquals(200, enviar("GET", ubicacion, null).statusCode());
    }

    @Test
    void consultarUnIdInexistenteDevuelve404() throws Exception {
        assertEquals(404, enviar("GET", "/cuentas/" + UUID.randomUUID(), null).statusCode());
    }

    @Test
    void consultarPorNumeroDevuelve200() throws Exception {
        HttpResponse<String> abierta = enviar("POST", "/cuentas",
                apertura(ClientesDePrueba.CLIENTE_ACTIVO, "CORRIENTE", "USD"));
        Matcher numero = NUMERO.matcher(abierta.body());
        assertTrue(numero.find());

        HttpResponse<String> respuesta = enviar("GET", "/cuentas/por-numero?numero=" + numero.group(1), null);

        assertEquals(200, respuesta.statusCode());
        assertTrue(respuesta.body().contains("\"moneda\":\"USD\""));
    }

    @Test
    void listarLasCuentasDeUnClienteDevuelveLasQueTiene() throws Exception {
        UUID cliente = ClientesDePrueba.CLIENTE_ACTIVO;
        abrirCuenta();

        HttpResponse<String> respuesta = enviar("GET", "/cuentas?clienteId=" + cliente, null);

        assertEquals(200, respuesta.statusCode());
        assertTrue(respuesta.body().contains(cliente.toString()));
    }

    @Test
    void abrirParaUnClienteInactivoDevuelve422() throws Exception {
        HttpResponse<String> respuesta = enviar("POST", "/cuentas",
                apertura(ClientesDePrueba.CLIENTE_INACTIVO, "AHORRO", "PEN"));

        assertEquals(422, respuesta.statusCode());
        assertTrue(respuesta.body().contains("inactivo"));
    }

    @Test
    void abrirParaUnClienteInexistenteDevuelve422() throws Exception {
        assertEquals(422, enviar("POST", "/cuentas", apertura(UUID.randomUUID(), "AHORRO", "PEN")).statusCode());
    }

    @Test
    void siNoSePuedeVerificarAlClienteDevuelve503() throws Exception {
        assertEquals(503, enviar("POST", "/cuentas",
                apertura(ClientesDePrueba.CLIENTE_SIN_RESPUESTA, "AHORRO", "PEN")).statusCode());
    }

    @Test
    void unaMonedaDesconocidaDevuelve400() throws Exception {
        assertEquals(400, enviar("POST", "/cuentas",
                apertura(ClientesDePrueba.CLIENTE_ACTIVO, "AHORRO", "EUR")).statusCode());
    }

    @Test
    void dosCuentasRecibenNumerosDistintos() throws Exception {
        Matcher primera = NUMERO.matcher(enviar("POST", "/cuentas",
                apertura(ClientesDePrueba.CLIENTE_ACTIVO, "AHORRO", "PEN")).body());
        Matcher segunda = NUMERO.matcher(enviar("POST", "/cuentas",
                apertura(ClientesDePrueba.CLIENTE_ACTIVO, "AHORRO", "PEN")).body());
        assertTrue(primera.find());
        assertTrue(segunda.find());

        assertNotEquals(primera.group(1), segunda.group(1));
    }

    @Test
    void bloquearDevuelve200ConLaCuentaBloqueadaYSuMotivo() throws Exception {
        String ubicacion = abrirCuenta();

        HttpResponse<String> respuesta = enviar("POST", ubicacion + "/bloquear", "{\"motivo\":\"Revisión interna\"}");

        assertEquals(200, respuesta.statusCode());
        assertTrue(respuesta.body().contains("\"estado\":\"BLOQUEADA\""));
        assertTrue(respuesta.body().contains("\"motivoBloqueo\":\"Revisión interna\""));
    }

    @Test
    void bloquearSinMotivoDevuelve400() throws Exception {
        String ubicacion = abrirCuenta();

        assertEquals(400, enviar("POST", ubicacion + "/bloquear", "{\"motivo\":\" \"}").statusCode());
    }

    @Test
    void desbloquearDevuelve200YLaCuentaVuelveAEstarActiva() throws Exception {
        String ubicacion = abrirCuenta();
        enviar("POST", ubicacion + "/bloquear", "{\"motivo\":\"Revisión\"}");

        HttpResponse<String> respuesta = enviar("POST", ubicacion + "/desbloquear", null);

        assertEquals(200, respuesta.statusCode());
        assertTrue(respuesta.body().contains("\"estado\":\"ACTIVA\""));
    }

    @Test
    void sinTokenElServicioDevuelve401() throws Exception {
        assertEquals(401, enviar("GET", "/cuentas/" + UUID.randomUUID(), null, null).statusCode());
    }

    @Test
    void unUsuarioConRolClienteRecibe403() throws Exception {
        String token = TokenDePrueba.tokenValido("CLIENTE");

        assertEquals(403, enviar("GET", "/cuentas/" + UUID.randomUUID(), null, token).statusCode());
    }

    @Test
    void unTokenFalsificadoRecibe401() throws Exception {
        String token = TokenDePrueba.tokenFalsificado("OPERADOR");

        assertEquals(401, enviar("GET", "/cuentas/" + UUID.randomUUID(), null, token).statusCode());
    }
}
