package pe.fincore.interbank_service.application.services;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import pe.fincore.interbank_service.TestcontainersConfiguration;
import pe.fincore.interbank_service.application.exceptions.EnvioNoEncontradoException;
import pe.fincore.interbank_service.application.services.EnviosService.Recepcion;
import pe.fincore.interbank_service.domain.model.Envio;
import pe.fincore.interbank_service.domain.model.EstadoDeEnvio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** La demora se sube a 30 s: así «todavía no responde» no depende de que la prueba sea rápida. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(properties = "fincore.camara.demora-segundos=30")
class EnviosServiceTest {

    private static final String CCI_ACEPTADO = "00200112345678901234";

    @Autowired
    private EnviosService servicio;
    @Autowired
    private JdbcClient jdbc;

    private Recepcion recibir(String cci) {
        return servicio.recibir(UUID.randomUUID(), cci, new BigDecimal("50.00"), "PEN");
    }

    /** Hace como si la orden hubiera llegado hace una hora, para que ya haya pasado la demora. */
    private void envejecer(UUID referencia) {
        jdbc.sql("UPDATE envios SET recibido_en = now() - interval '1 hour' WHERE referencia = :ref")
                .param("ref", referencia).update();
    }

    @Test
    void unaOrdenNuevaQuedaPendiente() {
        Recepcion recepcion = recibir(CCI_ACEPTADO);

        assertTrue(recepcion.nuevo());
        assertEquals(EstadoDeEnvio.PENDIENTE, recepcion.envio().estado());
    }

    @Test
    void laMismaOrdenDosVecesNoSeDuplica() {
        UUID referencia = UUID.randomUUID();

        Recepcion primera = servicio.recibir(referencia, CCI_ACEPTADO, new BigDecimal("50.00"), "PEN");
        Recepcion segunda = servicio.recibir(referencia, CCI_ACEPTADO, new BigDecimal("50.00"), "PEN");

        assertTrue(primera.nuevo());
        assertFalse(segunda.nuevo());
        assertEquals(primera.envio().referencia(), segunda.envio().referencia());
    }

    @Test
    void antesDeLaDemoraSigueYPendiente() {
        UUID referencia = recibir(CCI_ACEPTADO).envio().referencia();

        assertEquals(EstadoDeEnvio.PENDIENTE, servicio.consultar(referencia).estado());
    }

    @Test
    void despuesDeLaDemoraUnCciValidoQuedaAceptado() {
        UUID referencia = recibir(CCI_ACEPTADO).envio().referencia();
        envejecer(referencia);

        Envio envio = servicio.consultar(referencia);

        assertEquals(EstadoDeEnvio.ACEPTADA, envio.estado());
        assertNull(envio.motivo());
    }

    @Test
    void unCciQueTerminaEnCuatroCerosSeRechazaConSuMotivo() {
        UUID referencia = recibir("00200112345678900000").envio().referencia();
        envejecer(referencia);

        Envio envio = servicio.consultar(referencia);

        assertEquals(EstadoDeEnvio.RECHAZADA, envio.estado());
        assertTrue(envio.motivo().contains("inexistente"));
    }

    @Test
    void unaEntidadDesconocidaSeRechaza() {
        UUID referencia = recibir("77700112345678901234").envio().referencia();
        envejecer(referencia);

        assertEquals(EstadoDeEnvio.RECHAZADA, servicio.consultar(referencia).estado());
    }

    @Test
    void unCciQueTerminaEnCuatroNuevesNuncaSeResuelve() {
        UUID referencia = recibir("00200112345678909999").envio().referencia();
        envejecer(referencia);

        assertEquals(EstadoDeEnvio.PENDIENTE, servicio.consultar(referencia).estado());
    }

    @Test
    void elReporteDelDiaIncluyeLosEnviosYYaTraeSuResultado() {
        UUID referencia = recibir(CCI_ACEPTADO).envio().referencia();
        envejecer(referencia);

        Envio delDia = servicio.delDia(LocalDate.now(ZoneId.of("America/Lima"))).stream()
                .filter(e -> e.referencia().equals(referencia)).findFirst().orElseThrow();

        assertEquals(EstadoDeEnvio.ACEPTADA, delDia.estado());
    }

    @Test
    void consultarUnaReferenciaQueNoExisteLanzaNoEncontrado() {
        assertThrows(EnvioNoEncontradoException.class, () -> servicio.consultar(UUID.randomUUID()));
    }
}
