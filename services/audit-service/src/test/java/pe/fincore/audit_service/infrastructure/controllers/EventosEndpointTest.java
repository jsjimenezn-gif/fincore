package pe.fincore.audit_service.infrastructure.controllers;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import pe.fincore.audit_service.TestcontainersConfiguration;
import pe.fincore.audit_service.TokenDePrueba;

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

    private static String evento(UUID eventoId, UUID cuenta) {
        return ("{\"eventoId\":\"%s\",\"tipoEvento\":\"OPERACION_COMPLETADA\",\"ocurridoEn\":\"2026-11-30T10:00:00Z\","
                + "\"usuarioId\":\"%s\",\"transferenciaId\":\"%s\",\"tipoOperacion\":\"DEPOSITO\","
                + "\"cuentaOrigenId\":null,\"cuentaDestinoId\":\"%s\",\"clienteOrigenId\":null,\"clienteDestinoId\":null,"
                + "\"monto\":500.00,\"moneda\":\"PEN\",\"estado\":\"COMPLETADA\",\"motivo\":null}")
                .formatted(eventoId, UUID.randomUUID(), UUID.randomUUID(), cuenta);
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
        assertEquals(401, enviar("POST", "/eventos", evento(UUID.randomUUID(), UUID.randomUUID()), null, null).statusCode());
    }

    @Test
    void conUnaClaveInternaIncorrectaSeRechazaCon401() throws Exception {
        assertEquals(401, enviar("POST", "/eventos", evento(UUID.randomUUID(), UUID.randomUUID()), null, "otra").statusCode());
    }

    @Test
    void unEventoValidoSeRegistraCon201() throws Exception {
        HttpResponse<String> respuesta = enviar("POST", "/eventos", evento(UUID.randomUUID(), UUID.randomUUID()),
                null, CLAVE_INTERNA);

        assertEquals(201, respuesta.statusCode());
        assertTrue(respuesta.body().contains("\"nuevo\":true"));
    }

    @Test
    void unEventoRepetidoDevuelve200YNoSeDuplica() throws Exception {
        UUID eventoId = UUID.randomUUID();
        UUID cuenta = UUID.randomUUID();
        String cuerpo = evento(eventoId, cuenta);

        assertEquals(201, enviar("POST", "/eventos", cuerpo, null, CLAVE_INTERNA).statusCode());
        HttpResponse<String> repetido = enviar("POST", "/eventos", cuerpo, null, CLAVE_INTERNA);

        assertEquals(200, repetido.statusCode());
        assertTrue(repetido.body().contains("\"nuevo\":false"));
        HttpResponse<String> consulta = enviar("GET", "/auditoria?cuentaId=" + cuenta, null,
                TokenDePrueba.tokenValido("AUDITOR"), null);
        assertEquals(1, consulta.body().split(eventoId.toString(), -1).length - 1);
    }

    @Test
    void unEventoSinLosDatosObligatoriosDevuelve400() throws Exception {
        String sinUsuario = evento(UUID.randomUUID(), UUID.randomUUID()).replaceFirst("\"usuarioId\":\"[^\"]+\"", "\"usuarioId\":null");

        assertEquals(400, enviar("POST", "/eventos", sinUsuario, null, CLAVE_INTERNA).statusCode());
    }

    @Test
    void unaFechaConFormatoInvalidoDevuelve400() throws Exception {
        String cuerpo = evento(UUID.randomUUID(), UUID.randomUUID()).replace("2026-11-30T10:00:00Z", "ayer");

        assertEquals(400, enviar("POST", "/eventos", cuerpo, null, CLAVE_INTERNA).statusCode());
    }

    @Test
    void unAuditorPuedeConsultarLosRegistros() throws Exception {
        UUID eventoId = UUID.randomUUID();
        UUID cuenta = UUID.randomUUID();
        enviar("POST", "/eventos", evento(eventoId, cuenta), null, CLAVE_INTERNA);

        HttpResponse<String> respuesta = enviar("GET", "/auditoria?cuentaId=" + cuenta, null,
                TokenDePrueba.tokenValido("AUDITOR"), null);

        assertEquals(200, respuesta.statusCode());
        assertTrue(respuesta.body().contains(eventoId.toString()));
    }

    @Test
    void unOperadorNoPuedeConsultarLaAuditoria() throws Exception {
        assertEquals(403, enviar("GET", "/auditoria", null, TokenDePrueba.tokenValido("OPERADOR"), null).statusCode());
    }

    @Test
    void sinTokenLaConsultaDevuelve401() throws Exception {
        assertEquals(401, enviar("GET", "/auditoria", null, null, null).statusCode());
    }
}
