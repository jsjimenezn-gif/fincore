package pe.fincore.transaction_service.infrastructure.clients;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;
import pe.fincore.transaction_service.domain.model.Moneda;
import pe.fincore.transaction_service.domain.model.TipoCuenta;
import pe.fincore.transaction_service.domain.ports.DatosDeCuenta;
import pe.fincore.transaction_service.domain.ports.VerificacionDeCuentaNoDisponibleException;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CuentaHttpAdapterTest {

    private static final UUID ACTIVA = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID BLOQUEADA = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final UUID NO_EXISTE = UUID.fromString("00000000-0000-0000-0000-000000000003");
    private static final UUID ERROR_500 = UUID.fromString("00000000-0000-0000-0000-000000000004");
    private static final UUID CLIENTE = UUID.fromString("11111111-1111-1111-1111-111111111111");

    private HttpServer servidor;
    private final AtomicReference<String> autorizacionRecibida = new AtomicReference<>();

    private static String cuerpoDeCuenta(UUID id, String estado) {
        return "{\"id\":\"" + id + "\",\"clienteId\":\"" + CLIENTE + "\",\"tipo\":\"AHORRO\",\"moneda\":\"PEN\","
                + "\"numeroCuenta\":\"000000000001\",\"cci\":\"99900100000000000132\",\"estado\":\"" + estado
                + "\",\"motivoBloqueo\":null}";
    }

    @BeforeEach
    void levantarServidor() throws IOException {
        servidor = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        servidor.createContext("/cuentas/", intercambio -> {
            autorizacionRecibida.set(intercambio.getRequestHeaders().getFirst("Authorization"));
            String id = intercambio.getRequestURI().getPath().substring("/cuentas/".length());
            int estado = 200;
            String cuerpo;
            if (id.equals(ACTIVA.toString())) {
                cuerpo = cuerpoDeCuenta(ACTIVA, "ACTIVA");
            } else if (id.equals(BLOQUEADA.toString())) {
                cuerpo = cuerpoDeCuenta(BLOQUEADA, "BLOQUEADA");
            } else if (id.equals(NO_EXISTE.toString())) {
                estado = 404;
                cuerpo = "{}";
            } else {
                estado = 500;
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

    private CuentaHttpAdapter adaptador(String token) {
        RestClient cliente = RestClient.builder().baseUrl("http://localhost:" + servidor.getAddress().getPort()).build();
        return new CuentaHttpAdapter(cliente, () -> token);
    }

    @Test
    void unaCuentaActivaSeInterpretaCompleta() {
        Optional<DatosDeCuenta> datos = adaptador("pase").consultar(ACTIVA);

        assertTrue(datos.isPresent());
        assertEquals(CLIENTE, datos.get().clienteId());
        assertEquals(Moneda.PEN, datos.get().moneda());
        assertEquals(TipoCuenta.AHORRO, datos.get().tipo());
        assertTrue(datos.get().activa());
    }

    @Test
    void unaCuentaBloqueadaNoEstaActiva() {
        assertFalse(adaptador("pase").consultar(BLOQUEADA).orElseThrow().activa());
    }

    @Test
    void un404SignificaQueLaCuentaNoExiste() {
        assertTrue(adaptador("pase").consultar(NO_EXISTE).isEmpty());
    }

    @Test
    void reenviaElPaseDeQuienHaceLaSolicitud() {
        adaptador("mi-pase-123").consultar(ACTIVA);

        assertEquals("Bearer mi-pase-123", autorizacionRecibida.get());
    }

    @Test
    void unErrorDelServidorHaceQueLaVerificacionNoEsteDisponible() {
        assertThrows(VerificacionDeCuentaNoDisponibleException.class, () -> adaptador("pase").consultar(ERROR_500));
    }

    @Test
    void siElServicioEstaCaidoLaVerificacionNoEstaDisponible() {
        CuentaHttpAdapter adaptador = adaptador("pase");
        servidor.stop(0);

        assertThrows(VerificacionDeCuentaNoDisponibleException.class, () -> adaptador.consultar(ACTIVA));
    }

    @Test
    void sinPaseQueReenviarNoSeLlamaAlServicio() {
        assertThrows(VerificacionDeCuentaNoDisponibleException.class, () -> adaptador(null).consultar(ACTIVA));
        assertNull(autorizacionRecibida.get());
    }
}
