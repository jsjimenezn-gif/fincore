package pe.fincore.interbank_service.infrastructure.controllers;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import pe.fincore.interbank_service.TestcontainersConfiguration;
import pe.fincore.interbank_service.TokenDePrueba;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = "fincore.camara.demora-segundos=30")
class EnviosEndpointTest {

    private static final String CLAVE_INTERNA = "clave-interna-solo-desarrollo";

    private final HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();

    @Value("${local.server.port}")
    private int puerto;

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registro) {
        registro.add("fincore.seguridad.jwks-uri", TokenDePrueba::urlJwks);
        registro.add("fincore.seguridad.emisor", () -> TokenDePrueba.EMISOR);
    }

    private HttpResponse<String> enviar(String metodo, String ruta, String cuerpo, String claveInterna) throws Exception {
        HttpRequest.BodyPublisher contenido = cuerpo == null
                ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(cuerpo);
        HttpRequest.Builder solicitud = HttpRequest.newBuilder(URI.create("http://localhost:" + puerto + ruta))
                .header("Content-Type", "application/json")
                .method(metodo, contenido);
        if (claveInterna != null) {
            solicitud.header("X-Internal-Key", claveInterna);
        }
        return http.send(solicitud.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static String orden(UUID referencia, String monto) {
        return "{\"referencia\":\"%s\",\"cciDestino\":\"00200112345678901234\",\"monto\":%s,\"moneda\":\"PEN\"}".formatted(referencia, monto);
    }

    @Test
    void sinLaClaveInternaSeRechazaCon401() throws Exception {
        assertEquals(401, enviar("POST", "/envios", orden(UUID.randomUUID(), "50.00"), null).statusCode());
        assertEquals(401, enviar("GET", "/envios/" + UUID.randomUUID(), null, null).statusCode());
    }

    @Test
    void conUnaClaveInternaIncorrectaSeRechazaCon401() throws Exception {
        assertEquals(401, enviar("POST", "/envios", orden(UUID.randomUUID(), "50.00"), "otra").statusCode());
    }

    @Test
    void unaOrdenNuevaSeAceptaCon202YQuedaPendiente() throws Exception {
        HttpResponse<String> respuesta = enviar("POST", "/envios", orden(UUID.randomUUID(), "50.00"), CLAVE_INTERNA);

        assertEquals(202, respuesta.statusCode());
        assertTrue(respuesta.body().contains("\"estado\":\"PENDIENTE\""));
    }

    @Test
    void unaOrdenRepetidaDevuelve200() throws Exception {
        UUID referencia = UUID.randomUUID();
        String cuerpo = orden(referencia, "50.00");

        assertEquals(202, enviar("POST", "/envios", cuerpo, CLAVE_INTERNA).statusCode());
        assertEquals(200, enviar("POST", "/envios", cuerpo, CLAVE_INTERNA).statusCode());
    }

    @Test
    void consultarUnaOrdenDevuelveSuEstado() throws Exception {
        UUID referencia = UUID.randomUUID();
        enviar("POST", "/envios", orden(referencia, "75.50"), CLAVE_INTERNA);

        HttpResponse<String> respuesta = enviar("GET", "/envios/" + referencia, null, CLAVE_INTERNA);

        assertEquals(200, respuesta.statusCode());
        assertTrue(respuesta.body().contains("\"monto\":75.50"));
        assertTrue(respuesta.body().contains(referencia.toString()));
    }

    @Test
    void consultarUnaOrdenQueNoExisteDevuelve404() throws Exception {
        assertEquals(404, enviar("GET", "/envios/" + UUID.randomUUID(), null, CLAVE_INTERNA).statusCode());
    }

    @Test
    void unaOrdenConMontoNegativoDevuelve400() throws Exception {
        assertEquals(400, enviar("POST", "/envios", orden(UUID.randomUUID(), "-5.00"), CLAVE_INTERNA).statusCode());
    }

    @Test
    void elReporteDelDiaIncluyeLasOrdenesRecibidas() throws Exception {
        UUID referencia = UUID.randomUUID();
        enviar("POST", "/envios", orden(referencia, "50.00"), CLAVE_INTERNA);
        String hoy = LocalDate.now(ZoneId.of("America/Lima")).toString();

        HttpResponse<String> respuesta = enviar("GET", "/envios?fecha=" + hoy, null, CLAVE_INTERNA);

        assertEquals(200, respuesta.statusCode());
        assertTrue(respuesta.body().contains(referencia.toString()));
    }
}
