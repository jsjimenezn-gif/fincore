package pe.fincore.transaction_service.infrastructure.outbox;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import pe.fincore.transaction_service.CuentasDePrueba;
import pe.fincore.transaction_service.TestcontainersConfiguration;
import pe.fincore.transaction_service.application.usecases.OperarDineroUseCase;
import pe.fincore.transaction_service.application.usecases.OperarDineroUseCase.ComandoDeposito;
import pe.fincore.transaction_service.domain.model.ClaveIdempotencia;
import pe.fincore.transaction_service.domain.model.Dinero;
import pe.fincore.transaction_service.domain.model.Moneda;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Import({TestcontainersConfiguration.class, CuentasDePrueba.class})
@SpringBootTest(properties = "fincore.outbox.max-intentos=3")
class PublicadorDeOutboxTest {

    /** Un destino de mentira: anota lo que recibe y responde con el código que se le pida. */
    static final class Receptor {
        final HttpServer servidor;
        final AtomicInteger respuesta = new AtomicInteger(200);
        final List<String> cuerpos = new CopyOnWriteArrayList<>();
        final List<String> claves = new CopyOnWriteArrayList<>();

        Receptor() {
            try {
                servidor = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
                servidor.createContext("/eventos", intercambio -> {
                    cuerpos.add(new String(intercambio.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                    claves.add(intercambio.getRequestHeaders().getFirst("X-Internal-Key"));
                    byte[] bytes = "{}".getBytes(StandardCharsets.UTF_8);
                    intercambio.getResponseHeaders().add("Content-Type", "application/json");
                    intercambio.sendResponseHeaders(respuesta.get(), bytes.length);
                    try (OutputStream salida = intercambio.getResponseBody()) {
                        salida.write(bytes);
                    }
                });
                servidor.start();
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        }

        int puerto() {
            return servidor.getAddress().getPort();
        }

        long recibidos(UUID transferenciaId) {
            return cuerpos.stream().filter(c -> c.contains(transferenciaId.toString())).count();
        }
    }

    private static final Receptor AUDITORIA = new Receptor();
    private static final Receptor NOTIFICACIONES = new Receptor();

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registro) {
        registro.add("spring.cloud.discovery.client.simple.instances.audit-service[0].uri",
                () -> "http://localhost:" + AUDITORIA.puerto());
        registro.add("spring.cloud.discovery.client.simple.instances.notification-service[0].uri",
                () -> "http://localhost:" + NOTIFICACIONES.puerto());
    }

    @AfterAll
    static void detener() {
        AUDITORIA.servidor.stop(0);
        NOTIFICACIONES.servidor.stop(0);
    }

    @Autowired
    private PublicadorDeOutbox publicador;
    @Autowired
    private OperarDineroUseCase operar;
    @Autowired
    private JdbcClient jdbc;

    @BeforeEach
    void limpiar() {
        // Solo interesa el aviso de ESTA prueba: los de otras pruebas se dan por entregados.
        jdbc.sql("UPDATE outbox SET estado = 'PUBLICADO' WHERE estado <> 'PUBLICADO'").update();
        AUDITORIA.respuesta.set(200);
        NOTIFICACIONES.respuesta.set(200);
        AUDITORIA.cuerpos.clear();
        AUDITORIA.claves.clear();
        NOTIFICACIONES.cuerpos.clear();
        NOTIFICACIONES.claves.clear();
    }

    private UUID depositar() {
        UUID cuenta = CuentasDePrueba.registrar(Moneda.PEN);
        return operar.depositar(new ComandoDeposito(UUID.randomUUID(), new ClaveIdempotencia("k-" + UUID.randomUUID()),
                cuenta, Dinero.de("100.00", Moneda.PEN))).transferencia().id();
    }

    private String estado(UUID transferenciaId) {
        return jdbc.sql("SELECT estado FROM outbox WHERE payload ->> 'transferenciaId' = :id")
                .param("id", transferenciaId.toString()).query(String.class).single();
    }

    private int intentos(UUID transferenciaId) {
        return jdbc.sql("SELECT intentos FROM outbox WHERE payload ->> 'transferenciaId' = :id")
                .param("id", transferenciaId.toString()).query(Integer.class).single();
    }

    /** Salta la espera entre reintentos, para no tener que esperar de verdad. */
    private void adelantarElReintento(UUID transferenciaId) {
        jdbc.sql("UPDATE outbox SET siguiente_intento_en = now() WHERE payload ->> 'transferenciaId' = :id")
                .param("id", transferenciaId.toString()).update();
    }

    @Test
    void entregaElAvisoAAuditoriaYNotificacionesYLoDaPorPublicado() {
        UUID id = depositar();

        int publicados = publicador.publicarPendientes();

        assertEquals(1, publicados);
        assertEquals("PUBLICADO", estado(id));
        assertEquals(1, AUDITORIA.recibidos(id));
        assertEquals(1, NOTIFICACIONES.recibidos(id));
        // PostgreSQL reformatea el JSON (añade espacios): se compara el contenido, no el formato.
        assertTrue(AUDITORIA.cuerpos.get(0).replaceAll("\\s", "").contains("\"tipoEvento\":\"OPERACION_COMPLETADA\""));
        assertEquals("clave-interna-solo-desarrollo", AUDITORIA.claves.get(0));
    }

    @Test
    void siUnDestinoFallaElAvisoSigueEnLaColaYSeReintenta() {
        NOTIFICACIONES.respuesta.set(500);
        UUID id = depositar();

        assertEquals(0, publicador.publicarPendientes());

        assertEquals("PENDIENTE", estado(id));
        assertEquals(1, intentos(id));
        assertNotNull(jdbc.sql("SELECT ultimo_error FROM outbox WHERE payload ->> 'transferenciaId' = :id")
                .param("id", id.toString()).query(String.class).single());

        NOTIFICACIONES.respuesta.set(200);
        adelantarElReintento(id);
        assertEquals(1, publicador.publicarPendientes());

        assertEquals("PUBLICADO", estado(id));
        // El reparto es «al menos una vez»: ambos destinos recibieron el aviso DOS veces (uno de ellos
        // en el primer intento fallido). Por eso cada destino debe reconocer los avisos repetidos.
        assertEquals(2, AUDITORIA.recibidos(id));
        assertEquals(2, NOTIFICACIONES.recibidos(id));
    }

    @Test
    void despuesDeLosIntentosMaximosElAvisoQuedaMuertoYYaNoSeReparte() {
        AUDITORIA.respuesta.set(500);
        NOTIFICACIONES.respuesta.set(500);
        UUID id = depositar();

        for (int i = 0; i < 3; i++) {
            publicador.publicarPendientes();
            adelantarElReintento(id);
        }

        assertEquals("MUERTO", estado(id));
        assertEquals(3, intentos(id));
        assertEquals(0, publicador.publicarPendientes());
    }

    @Test
    void sinAvisosPendientesElCarteroNoHaceNada() {
        assertEquals(0, publicador.publicarPendientes());
    }
}
