package pe.fincore.notification_service.infrastructure.controllers;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import pe.fincore.notification_service.TestcontainersConfiguration;
import pe.fincore.notification_service.TokenDePrueba;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class EventosEndpointTest {

    private static final String CLAVE_INTERNA = "clave-interna-solo-desarrollo";

    private final HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();

    @Value("${local.server.port}")
    private int puerto;

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registro) {
        registro.add("fincore.seguridad.jwks-uri", TokenDePrueba::urlJwks);
        registro.add("fincore.seguridad.emisor", () -> TokenDePrueba.EMISOR);
    }

    private static String deposito(UUID eventoId, UUID cliente) {
        return ("{\"eventoId\":\"%s\",\"tipoEvento\":\"OPERACION_COMPLETADA\",\"ocurridoEn\":\"2026-11-30T10:00:00Z\","
                + "\"usuarioId\":\"%s\",\"transferenciaId\":\"%s\",\"tipoOperacion\":\"DEPOSITO\","
                + "\"cuentaOrigenId\":null,\"cuentaDestinoId\":\"%s\",\"clienteOrigenId\":null,\"clienteDestinoId\":\"%s\","
                + "\"monto\":500.00,\"moneda\":\"PEN\",\"estado\":\"COMPLETADA\",\"motivo\":null}")
                .formatted(eventoId, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), cliente);
    }

    private HttpResponse<String> enviar(String metodo, String ruta, String cuerpo, String token, String claveInterna)
            throws Exception {
        HttpRequest.BodyPublisher contenido = cuerpo == null
                ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(cuerpo);
        HttpRequest.Builder solicitud = HttpRequest.newBuilder(URI.create("http://localhost:" + puerto + ruta))
                .header("Content-Type", "application/json")
                .method(metodo, contenido);
        if (token != null) {
            solicitud.header("Authorization", "Bearer " + token);
        }
        if (claveInterna != null) {
            solicitud.header("X-Internal-Key", claveInterna);
        }
        return http.send(solicitud.build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void sinLaClaveInternaElEventoSeRechazaCon401() throws Exception {
        assertEquals(401, enviar("POST", "/eventos", deposito(UUID.randomUUID(), UUID.randomUUID()), null, null).statusCode());
    }

    @Test
    void unEventoValidoCreaLaNotificacionYSePuedeConsultar() throws Exception {
        UUID cliente = UUID.randomUUID();

        HttpResponse<String> recibido = enviar("POST", "/eventos", deposito(UUID.randomUUID(), cliente), null, CLAVE_INTERNA);
        HttpResponse<String> consulta = enviar("GET", "/notificaciones?clienteId=" + cliente, null,
                TokenDePrueba.tokenValido("OPERADOR"), null);

        assertEquals(201, recibido.statusCode());
        assertEquals(200, consulta.statusCode());
        assertTrue(consulta.body().contains("Depósito recibido"));
        assertTrue(consulta.body().contains("S/ 500.00"));
    }

    @Test
    void unEventoRepetidoDevuelve200YNoDuplicaLaNotificacion() throws Exception {
        UUID cliente = UUID.randomUUID();
        String cuerpo = deposito(UUID.randomUUID(), cliente);

        enviar("POST", "/eventos", cuerpo, null, CLAVE_INTERNA);
        HttpResponse<String> repetido = enviar("POST", "/eventos", cuerpo, null, CLAVE_INTERNA);

        assertEquals(200, repetido.statusCode());
        HttpResponse<String> consulta = enviar("GET", "/notificaciones?clienteId=" + cliente, null,
                TokenDePrueba.tokenValido("OPERADOR"), null);
        assertEquals(1, consulta.body().split("DEPOSITO_RECIBIDO", -1).length - 1);
    }

    @Test
    void unEventoSinLosDatosObligatoriosDevuelve400() throws Exception {
        String sinEstado = deposito(UUID.randomUUID(), UUID.randomUUID()).replace("\"estado\":\"COMPLETADA\"", "\"estado\":null");

        assertEquals(400, enviar("POST", "/eventos", sinEstado, null, CLAVE_INTERNA).statusCode());
    }

    @Test
    void unAuditorNoPuedeVerLasNotificaciones() throws Exception {
        assertEquals(403, enviar("GET", "/notificaciones?clienteId=" + UUID.randomUUID(), null,
                TokenDePrueba.tokenValido("AUDITOR"), null).statusCode());
    }

    @Test
    void sinTokenLaConsultaDevuelve401() throws Exception {
        assertEquals(401, enviar("GET", "/notificaciones?clienteId=" + UUID.randomUUID(), null, null, null).statusCode());
    }
}
