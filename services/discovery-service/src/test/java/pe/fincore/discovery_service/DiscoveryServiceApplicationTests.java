package pe.fincore.discovery_service;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class DiscoveryServiceApplicationTests {

    private final HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();

    @Value("${local.server.port}")
    private int puerto;

    private HttpResponse<String> get(String ruta) throws Exception {
        HttpRequest solicitud = HttpRequest.newBuilder(URI.create("http://localhost:" + puerto + ruta))
                .header("Accept", "application/json")
                .GET()
                .build();
        return http.send(solicitud, HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void elCatalogoDeServiciosResponde() throws Exception {
        assertEquals(200, get("/eureka/apps").statusCode());
    }

    @Test
    void elEstadoDeSaludEstaArriba() throws Exception {
        HttpResponse<String> respuesta = get("/actuator/health");

        assertEquals(200, respuesta.statusCode());
        assertTrue(respuesta.body().contains("UP"));
    }

    @Test
    void elPanelDeEurekaCarga() throws Exception {
        assertEquals(200, get("/").statusCode());
    }
}
