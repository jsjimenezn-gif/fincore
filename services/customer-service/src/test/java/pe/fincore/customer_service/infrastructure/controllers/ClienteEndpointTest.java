package pe.fincore.customer_service.infrastructure.controllers;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import pe.fincore.customer_service.TestcontainersConfiguration;
import pe.fincore.customer_service.TokenDePrueba;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ClienteEndpointTest {

    private final HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();

    @Value("${local.server.port}")
    private int puerto;

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registro) {
        registro.add("fincore.seguridad.jwks-uri", TokenDePrueba::urlJwks);
        registro.add("fincore.seguridad.emisor", () -> TokenDePrueba.EMISOR);
    }

    private String dniAleatorio() {
        return String.format("%08d", ThreadLocalRandom.current().nextInt(100_000_000));
    }

    private String cuerpoRegistro(String dni) {
        return """
                {"tipoDocumento":"DNI","numeroDocumento":"%s","nombres":"Ana María","apellidos":"Pérez Soto",\
                "correo":"ana@correo.pe","telefono":"987654321"}""".formatted(dni);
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

    /** Todas las llamadas «normales» se hacen como un operador con token válido. */
    private HttpResponse<String> enviar(String metodo, String ruta, String cuerpo) throws Exception {
        return enviar(metodo, ruta, cuerpo, TokenDePrueba.tokenValido("OPERADOR"));
    }

    private String registrar(String dni) throws Exception {
        HttpResponse<String> respuesta = enviar("POST", "/clientes", cuerpoRegistro(dni));
        assertEquals(201, respuesta.statusCode());
        return respuesta.headers().firstValue("Location").orElseThrow();
    }

    @Test
    void registrarDevuelve201ConLocationYElClienteActivo() throws Exception {
        HttpResponse<String> respuesta = enviar("POST", "/clientes", cuerpoRegistro(dniAleatorio()));

        assertEquals(201, respuesta.statusCode());
        assertTrue(respuesta.headers().firstValue("Location").orElseThrow().startsWith("/clientes/"));
        assertTrue(respuesta.body().contains("\"estado\":\"ACTIVO\""));
        assertTrue(respuesta.body().contains("\"nombres\":\"Ana María\""));
    }

    @Test
    void consultarPorIdDevuelve200() throws Exception {
        String ubicacion = registrar(dniAleatorio());

        HttpResponse<String> respuesta = enviar("GET", ubicacion, null);

        assertEquals(200, respuesta.statusCode());
        assertTrue(respuesta.body().contains("\"correo\":\"ana@correo.pe\""));
    }

    @Test
    void consultarUnIdInexistenteDevuelve404() throws Exception {
        assertEquals(404, enviar("GET", "/clientes/" + UUID.randomUUID(), null).statusCode());
    }

    @Test
    void consultarPorDocumentoDevuelve200() throws Exception {
        String dni = dniAleatorio();
        registrar(dni);

        HttpResponse<String> respuesta = enviar("GET", "/clientes/por-documento?tipo=DNI&numero=" + dni, null);

        assertEquals(200, respuesta.statusCode());
        assertTrue(respuesta.body().contains(dni));
    }

    @Test
    void registrarUnDocumentoRepetidoDevuelve409() throws Exception {
        String dni = dniAleatorio();
        registrar(dni);

        assertEquals(409, enviar("POST", "/clientes", cuerpoRegistro(dni)).statusCode());
    }

    @Test
    void unDniInvalidoDevuelve400ConUnMensajeClaro() throws Exception {
        HttpResponse<String> respuesta = enviar("POST", "/clientes", cuerpoRegistro("123"));

        assertEquals(400, respuesta.statusCode());
        assertTrue(respuesta.body().contains("formato"));
    }

    @Test
    void unTipoDeDocumentoDesconocidoDevuelve400() throws Exception {
        String cuerpo = cuerpoRegistro(dniAleatorio()).replace("\"DNI\"", "\"PASAPORTE\"");

        assertEquals(400, enviar("POST", "/clientes", cuerpo).statusCode());
    }

    @Test
    void actualizarElContactoDevuelve200ConLosNuevosDatos() throws Exception {
        String ubicacion = registrar(dniAleatorio());

        HttpResponse<String> respuesta = enviar("PUT", ubicacion + "/contacto",
                "{\"correo\":\"nuevo@correo.pe\",\"telefono\":\"+51 912 345 678\"}");

        assertEquals(200, respuesta.statusCode());
        assertTrue(respuesta.body().contains("\"correo\":\"nuevo@correo.pe\""));
        assertTrue(respuesta.body().contains("\"telefono\":\"912345678\""));
    }

    @Test
    void desactivarDevuelve204YLuegoElClienteNoPuedeActualizarseSuContacto() throws Exception {
        String ubicacion = registrar(dniAleatorio());

        assertEquals(204, enviar("POST", ubicacion + "/desactivar", null).statusCode());
        assertEquals(204, enviar("POST", ubicacion + "/desactivar", null).statusCode());

        HttpResponse<String> respuesta = enviar("PUT", ubicacion + "/contacto",
                "{\"correo\":\"nuevo@correo.pe\",\"telefono\":\"912345678\"}");
        assertEquals(409, respuesta.statusCode());
    }

    @Test
    void sinTokenElServicioDevuelve401AunSiSeLlamaDirectoSinPasarPorElGateway() throws Exception {
        assertEquals(401, enviar("GET", "/clientes/" + UUID.randomUUID(), null, null).statusCode());
    }

    @Test
    void unUsuarioConRolClienteRecibe403() throws Exception {
        String token = TokenDePrueba.tokenValido("CLIENTE");

        assertEquals(403, enviar("GET", "/clientes/" + UUID.randomUUID(), null, token).statusCode());
    }

    @Test
    void unTokenFalsificadoRecibe401() throws Exception {
        String token = TokenDePrueba.tokenFalsificado("OPERADOR");

        assertEquals(401, enviar("GET", "/clientes/" + UUID.randomUUID(), null, token).statusCode());
    }
}
