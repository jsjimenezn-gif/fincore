package pe.fincore.notification_service.application.services;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import pe.fincore.notification_service.EnvioDePrueba;
import pe.fincore.notification_service.TestcontainersConfiguration;
import pe.fincore.notification_service.domain.model.OperacionNotificable;
import pe.fincore.notification_service.domain.ports.NotificacionGuardada;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@Import({TestcontainersConfiguration.class, EnvioDePrueba.class})
@SpringBootTest
class NotificacionesServiceTest {

    @Autowired
    private NotificacionesService servicio;

    @BeforeEach
    void reiniciar() {
        EnvioDePrueba.ENVIOS.set(0);
        EnvioDePrueba.FALLAR.set(false);
    }

    private OperacionNotificable deposito(UUID evento, UUID cliente) {
        return new OperacionNotificable(evento, "DEPOSITO", "COMPLETADA", null, cliente, new BigDecimal("500.00"), "PEN", null);
    }

    @Test
    void procesaUnAvisoLoEnviaYLoDejaRegistradoComoEnviado() {
        UUID cliente = UUID.randomUUID();

        int enviadas = servicio.procesar(deposito(UUID.randomUUID(), cliente));

        assertEquals(1, enviadas);
        assertEquals(1, EnvioDePrueba.ENVIOS.get());
        List<NotificacionGuardada> guardadas = servicio.delCliente(cliente, 10);
        assertEquals(1, guardadas.size());
        assertEquals("ENVIADA", guardadas.get(0).estado());
        assertEquals("DEPOSITO_RECIBIDO", guardadas.get(0).plantilla());
    }

    @Test
    void elMismoAvisoRepetidoNoDuplicaLaNotificacionNiVuelveAEnviar() {
        UUID cliente = UUID.randomUUID();
        OperacionNotificable operacion = deposito(UUID.randomUUID(), cliente);

        servicio.procesar(operacion);
        int segunda = servicio.procesar(operacion);

        assertEquals(0, segunda);
        assertEquals(1, EnvioDePrueba.ENVIOS.get());
        assertEquals(1, servicio.delCliente(cliente, 10).size());
    }

    @Test
    void siElEnvioFallaQuedaPendienteYElReintentoLaCompleta() {
        UUID cliente = UUID.randomUUID();
        OperacionNotificable operacion = deposito(UUID.randomUUID(), cliente);
        EnvioDePrueba.FALLAR.set(true);

        assertThrows(IllegalStateException.class, () -> servicio.procesar(operacion));

        assertEquals("PENDIENTE", servicio.delCliente(cliente, 10).get(0).estado());

        EnvioDePrueba.FALLAR.set(false);
        assertEquals(1, servicio.procesar(operacion));

        assertEquals("ENVIADA", servicio.delCliente(cliente, 10).get(0).estado());
        assertEquals(1, servicio.delCliente(cliente, 10).size());
    }

    @Test
    void unaTransferenciaGeneraUnAvisoParaCadaCliente() {
        UUID ana = UUID.randomUUID();
        UUID luis = UUID.randomUUID();
        OperacionNotificable transferencia = new OperacionNotificable(UUID.randomUUID(), "TRANSFERENCIA", "COMPLETADA",
                ana, luis, new BigDecimal("120.00"), "PEN", null);

        assertEquals(2, servicio.procesar(transferencia));

        assertEquals("TRANSFERENCIA_ENVIADA", servicio.delCliente(ana, 10).get(0).plantilla());
        assertEquals("TRANSFERENCIA_RECIBIDA", servicio.delCliente(luis, 10).get(0).plantilla());
    }

    @Test
    void lasNotificacionesSeListanDeLaMasRecienteALaMasAntiguaYRespetanElLimite() {
        UUID cliente = UUID.randomUUID();
        for (int i = 0; i < 3; i++) {
            servicio.procesar(deposito(UUID.randomUUID(), cliente));
        }

        List<NotificacionGuardada> ultimas = servicio.delCliente(cliente, 2);

        assertEquals(2, ultimas.size());
        assertEquals(true, ultimas.get(0).id() > ultimas.get(1).id());
    }
}
