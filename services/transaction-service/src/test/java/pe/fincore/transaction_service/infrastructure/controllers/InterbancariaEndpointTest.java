package pe.fincore.transaction_service.infrastructure.controllers;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import pe.fincore.transaction_service.CamaraDePrueba;
import pe.fincore.transaction_service.CuentasDePrueba;
import pe.fincore.transaction_service.TestcontainersConfiguration;
import pe.fincore.transaction_service.TokenDePrueba;
import pe.fincore.transaction_service.domain.model.Moneda;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Import({TestcontainersConfiguration.class, CuentasDePrueba.class, CamaraDePrueba.class})
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class InterbancariaEndpointTest {

    private static final String CCI = "00200112345678901234";

    private final HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();

    @Value("${local.server.port}")
    private int puerto;

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registro) {
        registro.add("fincore.seguridad.jwks-uri", TokenDePrueba::urlJwks);
        registro.add("fincore.seguridad.emisor", () -> TokenDePrueba.EMISOR);
    }

    private HttpResponse<String> enviar(String metodo, String ruta, String cuerpo, String token, String clave) throws Exception {
        HttpRequest.BodyPublisher contenido = cuerpo == null
                ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(cuerpo);
        HttpRequest.Builder solicitud = HttpRequest.newBuilder(URI.create("http://localhost:" + puerto + ruta))
                .header("Content-Type", "application/json")
                .method(metodo, contenido);
        if (token != null) {
            solicitud.header("Authorization", "Bearer " + token);
        }
        if (clave != null) {
            solicitud.header("Idempotency-Key", clave);
        }
        return http.send(solicitud.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static String clave() {
        return "k-" + UUID.randomUUID();
    }

    private static String pedido(UUID cuenta, String cci, String monto) {
        return "{\"cuentaOrigenId\":\"%s\",\"cciDestino\":\"%s\",\"monto\":%s,\"moneda\":\"PEN\"}".formatted(cuenta, cci, monto);
    }

    private UUID cuentaConSaldo(String monto, String pase) throws Exception {
        UUID cuenta = CuentasDePrueba.registrar(Moneda.PEN);
        enviar("POST", "/depositos", "{\"cuentaId\":\"%s\",\"monto\":%s,\"moneda\":\"PEN\"}".formatted(cuenta, monto), pase, clave());
        return cuenta;
    }

    @Test
    void solicitarDevuelve202ConLaOperacionEnProceso() throws Exception {
        String pase = TokenDePrueba.tokenValido("OPERADOR");
        UUID cuenta = cuentaConSaldo("500.00", pase);

        HttpResponse<String> respuesta = enviar("POST", "/transferencias-interbancarias", pedido(cuenta, CCI, "120.00"), pase, clave());

        assertEquals(202, respuesta.statusCode());
        assertTrue(respuesta.body().contains("\"estado\":\"EN_PROCESO\""));
        assertTrue(respuesta.body().contains("\"tipo\":\"INTERBANCARIA\""));
        assertTrue(enviar("GET", "/saldos/" + cuenta, null, pase, null).body().contains("\"saldoReservado\":120.00"));
    }

    @Test
    void repetirLaSolicitudConLaMismaClaveDevuelve200() throws Exception {
        String pase = TokenDePrueba.tokenValido("OPERADOR");
        UUID cuenta = cuentaConSaldo("500.00", pase);
        String clave = clave();
        String solicitud = pedido(cuenta, CCI, "50.00");

        HttpResponse<String> primera = enviar("POST", "/transferencias-interbancarias", solicitud, pase, clave);
        HttpResponse<String> segunda = enviar("POST", "/transferencias-interbancarias", solicitud, pase, clave);

        assertEquals(202, primera.statusCode());
        assertEquals(200, segunda.statusCode());
        assertEquals("true", segunda.headers().firstValue("Idempotent-Replayed").orElseThrow());
        assertTrue(enviar("GET", "/saldos/" + cuenta, null, pase, null).body().contains("\"saldoReservado\":50.00"));
    }

    @Test
    void sinClaveDeIdempotenciaDevuelve400() throws Exception {
        String pase = TokenDePrueba.tokenValido("OPERADOR");
        UUID cuenta = cuentaConSaldo("500.00", pase);

        assertEquals(400, enviar("POST", "/transferencias-interbancarias", pedido(cuenta, CCI, "50.00"), pase, null).statusCode());
    }

    @Test
    void sinFondosDevuelve422() throws Exception {
        String pase = TokenDePrueba.tokenValido("OPERADOR");
        UUID cuenta = cuentaConSaldo("10.00", pase);

        HttpResponse<String> respuesta = enviar("POST", "/transferencias-interbancarias", pedido(cuenta, CCI, "50.00"), pase, clave());

        assertEquals(422, respuesta.statusCode());
        assertTrue(respuesta.body().contains("Fondos insuficientes"));
    }

    @Test
    void unCciDeNuestroBancoDevuelve400() throws Exception {
        String pase = TokenDePrueba.tokenValido("OPERADOR");
        UUID cuenta = cuentaConSaldo("500.00", pase);

        HttpResponse<String> respuesta = enviar("POST", "/transferencias-interbancarias",
                pedido(cuenta, "99900112345678901234", "50.00"), pase, clave());

        assertEquals(400, respuesta.statusCode());
        assertTrue(respuesta.body().contains("transferencia interna"));
    }

    @Test
    void laConciliacionDevuelve200ConSuReporte() throws Exception {
        String pase = TokenDePrueba.tokenValido("OPERADOR");
        String hoy = LocalDate.now(ZoneId.of("America/Lima")).toString();

        HttpResponse<String> respuesta = enviar("GET", "/conciliaciones/interbancarias?fecha=" + hoy, null, pase, null);

        assertEquals(200, respuesta.statusCode());
        assertTrue(respuesta.body().contains("\"diferencias\""));
        assertTrue(respuesta.body().contains("\"fecha\":\"" + hoy + "\""));
    }

    @Test
    void unUsuarioConRolClienteRecibe403() throws Exception {
        String pase = TokenDePrueba.tokenValido("CLIENTE");

        assertEquals(403, enviar("POST", "/transferencias-interbancarias", pedido(UUID.randomUUID(), CCI, "50.00"), pase, clave()).statusCode());
    }

    @Test
    void sinTokenElServicioDevuelve401() throws Exception {
        assertEquals(401, enviar("POST", "/transferencias-interbancarias", pedido(UUID.randomUUID(), CCI, "50.00"), null, clave()).statusCode());
    }
}
