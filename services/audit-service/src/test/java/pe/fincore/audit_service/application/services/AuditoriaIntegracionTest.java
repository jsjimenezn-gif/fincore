package pe.fincore.audit_service.application.services;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import pe.fincore.audit_service.TestcontainersConfiguration;
import pe.fincore.audit_service.domain.model.RegistroDeAuditoria;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Con una base de datos PostgreSQL real: aquí se demuestra que el registro es idempotente e inmutable. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
class AuditoriaIntegracionTest {

    @Autowired
    private AuditoriaService servicio;
    @Autowired
    private JdbcClient jdbc;

    private RegistroDeAuditoria registro(UUID actor, UUID transferencia, UUID origen, UUID destino) {
        return new RegistroDeAuditoria(UUID.randomUUID(), "OPERACION_COMPLETADA", actor, transferencia,
                "TRANSFERENCIA", origen, destino, new BigDecimal("120.00"), "PEN", "COMPLETADA", null, Instant.now());
    }

    @Test
    void registraUnEventoNuevo() {
        assertTrue(servicio.registrar(registro(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID())));
    }

    @Test
    void elMismoEventoDosVecesQuedaRegistradoUnaSolaVez() {
        UUID transferencia = UUID.randomUUID();
        RegistroDeAuditoria evento = registro(UUID.randomUUID(), transferencia, UUID.randomUUID(), UUID.randomUUID());

        assertTrue(servicio.registrar(evento));
        assertFalse(servicio.registrar(evento));

        assertEquals(1, servicio.consultar(null, null, transferencia, 10).size());
    }

    @Test
    void sePuedeConsultarPorActor() {
        UUID actor = UUID.randomUUID();
        servicio.registrar(registro(actor, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID()));
        servicio.registrar(registro(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID()));

        List<RegistroDeAuditoria> resultado = servicio.consultar(actor, null, null, 10);

        assertEquals(1, resultado.size());
        assertEquals(actor, resultado.get(0).actorId());
    }

    @Test
    void sePuedeConsultarPorCuentaYaSeaOrigenODestino() {
        UUID cuenta = UUID.randomUUID();
        servicio.registrar(registro(UUID.randomUUID(), UUID.randomUUID(), cuenta, UUID.randomUUID()));
        servicio.registrar(registro(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), cuenta));
        servicio.registrar(registro(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID()));

        assertEquals(2, servicio.consultar(null, cuenta, null, 10).size());
    }

    @Test
    void sePuedeConsultarPorTransferencia() {
        UUID transferencia = UUID.randomUUID();
        servicio.registrar(registro(UUID.randomUUID(), transferencia, UUID.randomUUID(), UUID.randomUUID()));

        assertEquals(1, servicio.consultar(null, null, transferencia, 10).size());
    }

    @Test
    void elLimiteDeResultadosSeRespeta() {
        UUID actor = UUID.randomUUID();
        for (int i = 0; i < 5; i++) {
            servicio.registrar(registro(actor, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID()));
        }

        assertEquals(2, servicio.consultar(actor, null, null, 2).size());
    }

    @Test
    void laBaseDeDatosNoPermiteModificarUnRegistro() {
        UUID actor = UUID.randomUUID();
        servicio.registrar(registro(actor, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID()));

        assertThrows(DataAccessException.class, () ->
                jdbc.sql("UPDATE registros_auditoria SET resultado = 'ALTERADO' WHERE actor_id = :actor")
                        .param("actor", actor).update());

        assertEquals("COMPLETADA", servicio.consultar(actor, null, null, 1).get(0).resultado());
    }

    @Test
    void laBaseDeDatosNoPermiteBorrarUnRegistro() {
        UUID actor = UUID.randomUUID();
        servicio.registrar(registro(actor, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID()));

        assertThrows(DataAccessException.class, () ->
                jdbc.sql("DELETE FROM registros_auditoria WHERE actor_id = :actor").param("actor", actor).update());

        assertEquals(1, servicio.consultar(actor, null, null, 10).size());
    }

    @Test
    void laBaseDeDatosNoPermiteVaciarLaTabla() {
        servicio.registrar(registro(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID()));

        assertThrows(DataAccessException.class, () -> jdbc.sql("TRUNCATE TABLE registros_auditoria").update());
    }
}
