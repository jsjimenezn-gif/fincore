package pe.fincore.account_service.infrastructure.clients;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;
import pe.fincore.account_service.domain.ports.EstadoDelCliente;
import pe.fincore.account_service.domain.ports.VerificacionDeClienteNoDisponibleException;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Prueba el adaptador contra un «customer-service de mentira» (un servidor muy simple hecho con el JDK). */
class ClienteHttpAdapterTest {

    private static final UUID ACTIVO = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID INACTIVO = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final UUID NO_EXISTE = UUID.fromString("00000000-0000-0000-0000-000000000003");
    private static final UUID ERROR_500 = UUID.fromString("00000000-0000-0000-0000-000000000004");
    private static final UUID PASE_RECHAZADO = UUID.fromString("00000000-0000-0000-0000-000000000005");
    private static final UUID RESPUESTA_RARA = UUID.fromString("00000000-0000-0000-0000-000000000006");

    private HttpServer servidor;
    private final AtomicReference<String> autorizacionRecibida = new AtomicReference<>();

    @BeforeEach
    void levantarServidor() throws IOException {
        servidor = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        servidor.createContext("/clientes/", intercambio -> {
            autorizacionRecibida.set(intercambio.getRequestHeaders().getFirst("Authorization"));
            String id = intercambio.getRequestURI().getPath().substring("/clientes/".length());
            int estado = 200;
            String cuerpo;
            if (id.equals(ACTIVO.toString())) {
                cuerpo = "{\"id\":\"" + id + "\",\"nombres\":\"Ana\",\"estado\":\"ACTIVO\"}";
            } else if (id.equals(INACTIVO.toString())) {
                cuerpo = "{\"id\":\"" + id + "\",\"estado\":\"INACTIVO\"}";
            } else if (id.equals(NO_EXISTE.toString())) {
                estado = 404;
                cuerpo = "{\"title\":\"Cliente no encontrado\"}";
            } else if (id.equals(ERROR_500.toString())) {
                estado = 500;
                cuerpo = "{}";
            } else if (id.equals(PASE_RECHAZADO.toString())) {
                estado = 401;
                cuerpo = "{}";
            } else {
                cuerpo = "{\"algo\":\"inesperado\"}";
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

    private ClienteHttpAdapter adaptador(String token) {
        RestClient cliente = RestClient.builder().baseUrl("http://localhost:" + servidor.getAddress().getPort()).build();
        return new ClienteHttpAdapter(cliente, () -> token);
    }

    @Test
    void unClienteActivoSeReconoceComoActivo() {
        assertEquals(EstadoDelCliente.ACTIVO, adaptador("pase").consultar(ACTIVO));
    }

    @Test
    void unClienteInactivoSeReconoceComoInactivo() {
        assertEquals(EstadoDelCliente.INACTIVO, adaptador("pase").consultar(INACTIVO));
    }

    @Test
    void un404SignificaQueElClienteNoExiste() {
        assertEquals(EstadoDelCliente.NO_EXISTE, adaptador("pase").consultar(NO_EXISTE));
    }

    @Test
    void reenviaElPaseDeQuienHaceLaSolicitud() {
        adaptador("mi-pase-123").consultar(ACTIVO);

        assertEquals("Bearer mi-pase-123", autorizacionRecibida.get());
    }

    @Test
    void unErrorDelServidorHaceQueLaVerificacionNoEsteDisponible() {
        assertThrows(VerificacionDeClienteNoDisponibleException.class, () -> adaptador("pase").consultar(ERROR_500));
    }

    @Test
    void siCustomerRechazaElPaseLaVerificacionNoEstaDisponible() {
        assertThrows(VerificacionDeClienteNoDisponibleException.class, () -> adaptador("pase").consultar(PASE_RECHAZADO));
    }

    @Test
    void siElServicioEstaCaidoLaVerificacionNoEstaDisponible() {
        ClienteHttpAdapter adaptador = adaptador("pase");
        servidor.stop(0);

        assertThrows(VerificacionDeClienteNoDisponibleException.class, () -> adaptador.consultar(ACTIVO));
    }

    @Test
    void sinPaseQueReenviarNoSeLlamaAlServicio() {
        assertThrows(VerificacionDeClienteNoDisponibleException.class, () -> adaptador(null).consultar(ACTIVO));
        assertEquals(null, autorizacionRecibida.get());
    }

    @Test
    void unaRespuestaInesperadaHaceQueLaVerificacionNoEsteDisponible() {
        assertThrows(VerificacionDeClienteNoDisponibleException.class, () -> adaptador("pase").consultar(RESPUESTA_RARA));
    }
}
