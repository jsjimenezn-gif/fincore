package pe.fincore.transaction_service.infrastructure.controllers;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import pe.fincore.transaction_service.CuentasDePrueba;
import pe.fincore.transaction_service.TestcontainersConfiguration;
import pe.fincore.transaction_service.TokenDePrueba;
import pe.fincore.transaction_service.domain.model.Moneda;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Import({TestcontainersConfiguration.class, CuentasDePrueba.class})
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class OperacionEndpointTest {

    private final HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();

    @Value("${local.server.port}")
    private int puerto;

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registro) {
        registro.add("fincore.seguridad.jwks-uri", TokenDePrueba::urlJwks);
        registro.add("fincore.seguridad.emisor", () -> TokenDePrueba.EMISOR);
    }

    private static String clave() {
        return "k-" + UUID.randomUUID();
    }

    private static String cuerpo(UUID cuenta, String monto) {
        return "{\"cuentaId\":\"%s\",\"monto\":%s,\"moneda\":\"PEN\"}".formatted(cuenta, monto);
    }

    private static String cuerpoTransferencia(UUID origen, UUID destino, String monto) {
        return "{\"cuentaOrigenId\":\"%s\",\"cuentaDestinoId\":\"%s\",\"monto\":%s,\"moneda\":\"PEN\"}"
                .formatted(origen, destino, monto);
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

    private String operador() {
        return TokenDePrueba.tokenValido("OPERADOR");
    }

    private HttpResponse<String> depositar(UUID cuenta, String monto) throws Exception {
        return enviar("POST", "/depositos", cuerpo(cuenta, monto), operador(), clave());
    }

    @Test
    void depositarDevuelve201ConUnaOperacionCompletada() throws Exception {
        UUID cuenta = CuentasDePrueba.registrar(Moneda.PEN);

        HttpResponse<String> respuesta = depositar(cuenta, "500.00");

        assertEquals(201, respuesta.statusCode());
        assertEquals("false", respuesta.headers().firstValue("Idempotent-Replayed").orElseThrow());
        assertTrue(respuesta.body().contains("\"estado\":\"COMPLETADA\""));
        assertTrue(respuesta.body().contains("\"tipo\":\"DEPOSITO\""));
    }

    @Test
    void repetirElMismoDepositoConLaMismaClaveDevuelve200SinDuplicar() throws Exception {
        UUID cuenta = CuentasDePrueba.registrar(Moneda.PEN);
        String clave = clave();
        String solicitud = cuerpo(cuenta, "100.00");
        // La clave pertenece a cada usuario: las dos solicitudes deben venir de la MISMA persona (el mismo pase).
        String pase = operador();

        HttpResponse<String> primera = enviar("POST", "/depositos", solicitud, pase, clave);
        HttpResponse<String> segunda = enviar("POST", "/depositos", solicitud, pase, clave);

        assertEquals(201, primera.statusCode());
        assertEquals(200, segunda.statusCode());
        assertEquals("true", segunda.headers().firstValue("Idempotent-Replayed").orElseThrow());
        assertEquals(primera.body(), segunda.body());
        assertTrue(enviar("GET", "/saldos/" + cuenta, null, operador(), null).body().contains("\"saldoDisponible\":100.00"));
    }

    @Test
    void sinClaveDeIdempotenciaDevuelve400() throws Exception {
        UUID cuenta = CuentasDePrueba.registrar(Moneda.PEN);

        assertEquals(400, enviar("POST", "/depositos", cuerpo(cuenta, "10.00"), operador(), null).statusCode());
    }

    @Test
    void elSaldoSeMuestraConDosDecimales() throws Exception {
        UUID cuenta = CuentasDePrueba.registrar(Moneda.PEN);
        depositar(cuenta, "200.5");

        HttpResponse<String> respuesta = enviar("GET", "/saldos/" + cuenta, null, operador(), null);

        assertEquals(200, respuesta.statusCode());
        assertTrue(respuesta.body().contains("\"saldoDisponible\":200.50"));
        assertTrue(respuesta.body().contains("\"moneda\":\"PEN\""));
    }

    @Test
    void transferirMueveElDineroYActualizaLosDosSaldos() throws Exception {
        UUID ana = CuentasDePrueba.registrar(Moneda.PEN);
        UUID luis = CuentasDePrueba.registrar(Moneda.PEN);
        depositar(ana, "500.00");

        HttpResponse<String> respuesta = enviar("POST", "/transferencias",
                cuerpoTransferencia(ana, luis, "120.00"), operador(), clave());

        assertEquals(201, respuesta.statusCode());
        assertTrue(enviar("GET", "/saldos/" + ana, null, operador(), null).body().contains("\"saldoDisponible\":380.00"));
        assertTrue(enviar("GET", "/saldos/" + luis, null, operador(), null).body().contains("\"saldoDisponible\":120.00"));
    }

    @Test
    void transferirMasDeLoQueHayDevuelve422Rechazada() throws Exception {
        UUID ana = CuentasDePrueba.registrar(Moneda.PEN);
        UUID luis = CuentasDePrueba.registrar(Moneda.PEN);
        depositar(ana, "50.00");

        HttpResponse<String> respuesta = enviar("POST", "/transferencias",
                cuerpoTransferencia(ana, luis, "60.00"), operador(), clave());

        assertEquals(422, respuesta.statusCode());
        assertTrue(respuesta.body().contains("Fondos insuficientes"));
        assertTrue(respuesta.body().contains("RECHAZADA"));
    }

    @Test
    void reutilizarLaClaveConOtroMontoDevuelve422() throws Exception {
        UUID cuenta = CuentasDePrueba.registrar(Moneda.PEN);
        String clave = clave();
        String pase = operador();
        enviar("POST", "/depositos", cuerpo(cuenta, "100.00"), pase, clave);

        HttpResponse<String> respuesta = enviar("POST", "/depositos", cuerpo(cuenta, "999.00"), pase, clave);

        assertEquals(422, respuesta.statusCode());
        assertTrue(respuesta.body().contains("idempotencia"));
    }

    @Test
    void retirarDevuelve201YBajaElSaldo() throws Exception {
        UUID cuenta = CuentasDePrueba.registrar(Moneda.PEN);
        depositar(cuenta, "300.00");

        HttpResponse<String> respuesta = enviar("POST", "/retiros", cuerpo(cuenta, "100.00"), operador(), clave());

        assertEquals(201, respuesta.statusCode());
        assertTrue(respuesta.body().contains("\"tipo\":\"RETIRO\""));
        assertTrue(enviar("GET", "/saldos/" + cuenta, null, operador(), null).body().contains("\"saldoDisponible\":200.00"));
    }

    @Test
    void unaCuentaQueNoExisteDevuelve404() throws Exception {
        assertEquals(404, depositar(UUID.randomUUID(), "10.00").statusCode());
    }

    @Test
    void unMontoConMasDeDosDecimalesDevuelve400() throws Exception {
        UUID cuenta = CuentasDePrueba.registrar(Moneda.PEN);

        assertEquals(400, depositar(cuenta, "10.001").statusCode());
    }

    @Test
    void elHistorialDeMovimientosSeConsultaConElSentidoDeCadaAsiento() throws Exception {
        UUID cuenta = CuentasDePrueba.registrar(Moneda.PEN);
        depositar(cuenta, "50.00");

        HttpResponse<String> respuesta = enviar("GET", "/saldos/" + cuenta + "/movimientos?limite=5", null, operador(), null);

        assertEquals(200, respuesta.statusCode());
        assertTrue(respuesta.body().contains("\"tipo\":\"CREDITO\""));
    }

    @Test
    void sinTokenElServicioDevuelve401() throws Exception {
        assertEquals(401, enviar("GET", "/saldos/" + UUID.randomUUID(), null, null, null).statusCode());
    }

    @Test
    void unUsuarioConRolClienteRecibe403() throws Exception {
        String token = TokenDePrueba.tokenValido("CLIENTE");

        assertEquals(403, enviar("GET", "/saldos/" + UUID.randomUUID(), null, token, null).statusCode());
    }

    @Test
    void unTokenFalsificadoRecibe401() throws Exception {
        String token = TokenDePrueba.tokenFalsificado("OPERADOR");

        assertEquals(401, enviar("GET", "/saldos/" + UUID.randomUUID(), null, token, null).statusCode());
    }
}
