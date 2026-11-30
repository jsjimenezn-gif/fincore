package pe.fincore.transaction_service.infrastructure.clients;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;
import pe.fincore.transaction_service.domain.model.CciDestino;
import pe.fincore.transaction_service.domain.model.Dinero;
import pe.fincore.transaction_service.domain.model.Moneda;
import pe.fincore.transaction_service.domain.model.RegistroRemoto;
import pe.fincore.transaction_service.domain.ports.CamaraNoDisponibleException;
import pe.fincore.transaction_service.domain.ports.EnvioACamara;
import pe.fincore.transaction_service.domain.ports.RespuestaDeCamara;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CamaraHttpAdapterTest {

    private static final UUID ACEPTADA = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID RECHAZADA = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final UUID DESCONOCIDA = UUID.fromString("00000000-0000-0000-0000-000000000003");

    private HttpServer servidor;
    private final AtomicInteger respuestaAlEnviar = new AtomicInteger(202);
    private final AtomicReference<String> claveRecibida = new AtomicReference<>();
    private final AtomicReference<String> cuerpoRecibido = new AtomicReference<>();

    private static String registro(UUID referencia, String estado, String motivo, String monto) {
        return "{\"referencia\":\"" + referencia + "\",\"cciDestino\":\"00200112345678901234\",\"monto\":" + monto
                + ",\"moneda\":\"PEN\",\"estado\":\"" + estado + "\",\"motivo\":" + (motivo == null ? "null" : "\"" + motivo + "\"")
                + ",\"recibidoEn\":\"2026-11-30T10:00:00Z\"}";
    }

    @BeforeEach
    void levantarServidor() throws IOException {
        servidor = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        servidor.createContext("/envios", intercambio -> {
            claveRecibida.set(intercambio.getRequestHeaders().getFirst("X-Internal-Key"));
            String metodo = intercambio.getRequestMethod();
            String ruta = intercambio.getRequestURI().getPath();
            int estado = 200;
            String cuerpo;
            if ("POST".equals(metodo)) {
                cuerpoRecibido.set(new String(intercambio.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                estado = respuestaAlEnviar.get();
                cuerpo = "{}";
            } else if (ruta.equals("/envios")) {
                cuerpo = "[" + registro(ACEPTADA, "ACEPTADA", null, "50.00") + ","
                        + registro(RECHAZADA, "RECHAZADA", "Cuenta destino inexistente", "120.50") + "]";
            } else if (ruta.endsWith(ACEPTADA.toString())) {
                cuerpo = registro(ACEPTADA, "ACEPTADA", null, "50.00");
            } else if (ruta.endsWith(RECHAZADA.toString())) {
                cuerpo = registro(RECHAZADA, "RECHAZADA", "Cuenta destino inexistente", "120.50");
            } else {
                estado = 404;
                cuerpo = "{}";
            }
            byte[] bytes = cuerpo.getBytes(StandardCharsets.UTF_8);
            intercambio.getResponseHeaders().add("Content-Type", "application/json");
            intercambio.sendResponseHeaders(estado, bytes.length);
            try (OutputStream salida = intercambio.getResponseBody()) {
                salida.write(bytes);
            }
        });
        servidor.start();
    }

    @AfterEach
    void detenerServidor() {
        servidor.stop(0);
    }

    private CamaraHttpAdapter adaptador() {
        RestClient cliente = RestClient.builder().baseUrl("http://localhost:" + servidor.getAddress().getPort()).build();
        return new CamaraHttpAdapter(cliente, "clave-de-prueba");
    }

    @Test
    void enviarMandaLaOrdenConLaClaveInternaYLosDatosCorrectos() {
        UUID referencia = UUID.randomUUID();

        adaptador().enviar(new EnvioACamara(referencia, new CciDestino("00200112345678901234"), Dinero.de("50", Moneda.PEN)));

        assertEquals("clave-de-prueba", claveRecibida.get());
        assertTrue(cuerpoRecibido.get().contains(referencia.toString()));
        assertTrue(cuerpoRecibido.get().contains("00200112345678901234"));
        assertTrue(cuerpoRecibido.get().contains("\"monto\":50.00"));
    }

    @Test
    void siLaCamaraRespondeConErrorAlEnviarSeLanzaElError() {
        respuestaAlEnviar.set(500);

        assertThrows(CamaraNoDisponibleException.class, () -> adaptador().enviar(
                new EnvioACamara(UUID.randomUUID(), new CciDestino("00200112345678901234"), Dinero.de("50", Moneda.PEN))));
    }

    @Test
    void consultarInterpretaUnaOperacionAceptada() {
        RespuestaDeCamara respuesta = adaptador().consultar(ACEPTADA);

        assertEquals("ACEPTADA", respuesta.estado());
        assertNull(respuesta.motivo());
    }

    @Test
    void consultarInterpretaUnaOperacionRechazadaConSuMotivo() {
        RespuestaDeCamara respuesta = adaptador().consultar(RECHAZADA);

        assertEquals("RECHAZADA", respuesta.estado());
        assertEquals("Cuenta destino inexistente", respuesta.motivo());
    }

    @Test
    void consultarUnaReferenciaDesconocidaLanzaElError() {
        assertThrows(CamaraNoDisponibleException.class, () -> adaptador().consultar(DESCONOCIDA));
    }

    @Test
    void listarDelDiaInterpretaTodosLosRegistros() {
        List<RegistroRemoto> registros = adaptador().listarDelDia(LocalDate.of(2026, 11, 30));

        assertEquals(2, registros.size());
        assertEquals(ACEPTADA, registros.get(0).referencia());
        assertEquals(Dinero.de("50.00", Moneda.PEN), registros.get(0).monto());
        assertEquals("RECHAZADA", registros.get(1).estado());
        assertEquals(Dinero.de("120.50", Moneda.PEN), registros.get(1).monto());
    }
}
