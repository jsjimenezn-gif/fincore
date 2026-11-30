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
import pe.fincore.transaction_service.domain.model.TipoCuenta;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Import({TestcontainersConfiguration.class, CuentasDePrueba.class})
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ConversionEndpointTest {

    private static final Pattern ID_DE_COTIZACION = Pattern.compile("\"id\"\\s*:\\s*\"([0-9a-f-]{36})\"");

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

    private static String pedidoDeCotizacion(String origen, String destino, String monto) {
        return "{\"monedaOrigen\":\"%s\",\"monedaDestino\":\"%s\",\"monto\":%s}".formatted(origen, destino, monto);
    }

    private static String pedidoDeConversion(UUID origen, UUID destino, String cotizacionId) {
        return "{\"cuentaOrigenId\":\"%s\",\"cuentaDestinoId\":\"%s\",\"cotizacionId\":\"%s\"}"
                .formatted(origen, destino, cotizacionId);
    }

    private String idDe(HttpResponse<String> respuesta) {
        Matcher coincidencia = ID_DE_COTIZACION.matcher(respuesta.body());
        assertTrue(coincidencia.find());
        return coincidencia.group(1);
    }

    private void depositarSoles(UUID cuenta, String monto, String pase) throws Exception {
        enviar("POST", "/depositos", "{\"cuentaId\":\"%s\",\"monto\":%s,\"moneda\":\"PEN\"}".formatted(cuenta, monto), pase, clave());
    }

    @Test
    void cotizarDevuelve201ConLaTasaYElMontoDestino() throws Exception {
        String pase = TokenDePrueba.tokenValido("OPERADOR");

        HttpResponse<String> respuesta = enviar("POST", "/cotizaciones", pedidoDeCotizacion("PEN", "USD", "376.50"), pase, null);

        assertEquals(201, respuesta.statusCode());
        assertTrue(respuesta.body().contains("\"montoDestino\":100.00"));
        assertTrue(respuesta.body().contains("\"tasa\":3.7650"));
    }

    @Test
    void convertirDevuelve201YActualizaLosSaldos() throws Exception {
        String pase = TokenDePrueba.tokenValido("OPERADOR");
        UUID cliente = UUID.randomUUID();
        UUID pen = CuentasDePrueba.registrarDeCliente(cliente, Moneda.PEN, TipoCuenta.AHORRO);
        UUID usd = CuentasDePrueba.registrarDeCliente(cliente, Moneda.USD, TipoCuenta.AHORRO);
        depositarSoles(pen, "1000.00", pase);
        String cotizacion = idDe(enviar("POST", "/cotizaciones", pedidoDeCotizacion("PEN", "USD", "376.50"), pase, null));

        HttpResponse<String> respuesta = enviar("POST", "/conversiones", pedidoDeConversion(pen, usd, cotizacion), pase, clave());

        assertEquals(201, respuesta.statusCode());
        assertTrue(respuesta.body().contains("\"tipo\":\"CONVERSION\""));
        assertTrue(enviar("GET", "/saldos/" + usd, null, pase, null).body().contains("\"saldoDisponible\":100.00"));
        assertTrue(enviar("GET", "/saldos/" + pen, null, pase, null).body().contains("\"saldoDisponible\":623.50"));
    }

    @Test
    void repetirLaConversionConLaMismaClaveDevuelve200SinConvertirDeNuevo() throws Exception {
        String pase = TokenDePrueba.tokenValido("OPERADOR");
        UUID cliente = UUID.randomUUID();
        UUID pen = CuentasDePrueba.registrarDeCliente(cliente, Moneda.PEN, TipoCuenta.AHORRO);
        UUID usd = CuentasDePrueba.registrarDeCliente(cliente, Moneda.USD, TipoCuenta.AHORRO);
        depositarSoles(pen, "1000.00", pase);
        String cotizacion = idDe(enviar("POST", "/cotizaciones", pedidoDeCotizacion("PEN", "USD", "376.50"), pase, null));
        String clave = clave();
        String solicitud = pedidoDeConversion(pen, usd, cotizacion);

        HttpResponse<String> primera = enviar("POST", "/conversiones", solicitud, pase, clave);
        HttpResponse<String> segunda = enviar("POST", "/conversiones", solicitud, pase, clave);

        assertEquals(201, primera.statusCode());
        assertEquals(200, segunda.statusCode());
        assertEquals("true", segunda.headers().firstValue("Idempotent-Replayed").orElseThrow());
        assertTrue(enviar("GET", "/saldos/" + usd, null, pase, null).body().contains("\"saldoDisponible\":100.00"));
    }

    @Test
    void convertirSinFondosDevuelve422() throws Exception {
        String pase = TokenDePrueba.tokenValido("OPERADOR");
        UUID cliente = UUID.randomUUID();
        UUID pen = CuentasDePrueba.registrarDeCliente(cliente, Moneda.PEN, TipoCuenta.AHORRO);
        UUID usd = CuentasDePrueba.registrarDeCliente(cliente, Moneda.USD, TipoCuenta.AHORRO);
        String cotizacion = idDe(enviar("POST", "/cotizaciones", pedidoDeCotizacion("PEN", "USD", "376.50"), pase, null));

        HttpResponse<String> respuesta = enviar("POST", "/conversiones", pedidoDeConversion(pen, usd, cotizacion), pase, clave());

        assertEquals(422, respuesta.statusCode());
        assertTrue(respuesta.body().contains("Fondos insuficientes"));
    }

    @Test
    void unaCotizacionQueNoExisteDevuelve404() throws Exception {
        String pase = TokenDePrueba.tokenValido("OPERADOR");
        UUID cliente = UUID.randomUUID();
        UUID pen = CuentasDePrueba.registrarDeCliente(cliente, Moneda.PEN, TipoCuenta.AHORRO);
        UUID usd = CuentasDePrueba.registrarDeCliente(cliente, Moneda.USD, TipoCuenta.AHORRO);

        assertEquals(404, enviar("POST", "/conversiones", pedidoDeConversion(pen, usd, UUID.randomUUID().toString()), pase, clave()).statusCode());
    }

    @Test
    void sinClaveDeIdempotenciaDevuelve400() throws Exception {
        String pase = TokenDePrueba.tokenValido("OPERADOR");
        UUID cliente = UUID.randomUUID();
        UUID pen = CuentasDePrueba.registrarDeCliente(cliente, Moneda.PEN, TipoCuenta.AHORRO);
        UUID usd = CuentasDePrueba.registrarDeCliente(cliente, Moneda.USD, TipoCuenta.AHORRO);

        assertEquals(400, enviar("POST", "/conversiones", pedidoDeConversion(pen, usd, UUID.randomUUID().toString()), pase, null).statusCode());
    }

    @Test
    void cotizarConLaMismaMonedaDevuelve400() throws Exception {
        String pase = TokenDePrueba.tokenValido("OPERADOR");

        assertEquals(400, enviar("POST", "/cotizaciones", pedidoDeCotizacion("PEN", "PEN", "10.00"), pase, null).statusCode());
    }

    @Test
    void unUsuarioConRolClienteRecibe403() throws Exception {
        String pase = TokenDePrueba.tokenValido("CLIENTE");

        assertEquals(403, enviar("POST", "/cotizaciones", pedidoDeCotizacion("PEN", "USD", "10.00"), pase, null).statusCode());
    }

    @Test
    void sinTokenElServicioDevuelve401() throws Exception {
        assertEquals(401, enviar("POST", "/cotizaciones", pedidoDeCotizacion("PEN", "USD", "10.00"), null, null).statusCode());
    }
}
