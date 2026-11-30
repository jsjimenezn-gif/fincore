package pe.fincore.notification_service.domain.model;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlantillasDeNotificacionTest {

    private static final UUID EVENTO = UUID.randomUUID();
    private static final UUID ANA = UUID.randomUUID();
    private static final UUID LUIS = UUID.randomUUID();

    private OperacionNotificable op(String tipo, String estado, UUID origen, UUID destino, String monto, String moneda,
                                    String motivo) {
        return new OperacionNotificable(EVENTO, tipo, estado, origen, destino, new BigDecimal(monto), moneda, motivo);
    }

    @Test
    void unDepositoCompletadoAvisaAlClienteDestino() {
        List<Notificacion> avisos = PlantillasDeNotificacion.para(op("DEPOSITO", "COMPLETADA", null, ANA, "500", "PEN", null));

        assertEquals(1, avisos.size());
        assertEquals(ANA, avisos.get(0).clienteId());
        assertEquals("DEPOSITO_RECIBIDO", avisos.get(0).plantilla());
        assertTrue(avisos.get(0).mensaje().contains("S/ 500.00"));
    }

    @Test
    void unRetiroCompletadoAvisaAlClienteOrigen() {
        List<Notificacion> avisos = PlantillasDeNotificacion.para(op("RETIRO", "COMPLETADA", ANA, null, "100.5", "PEN", null));

        assertEquals(1, avisos.size());
        assertEquals("RETIRO_REALIZADO", avisos.get(0).plantilla());
        assertTrue(avisos.get(0).mensaje().contains("S/ 100.50"));
    }

    @Test
    void unaTransferenciaAvisaALosDosClientes() {
        List<Notificacion> avisos = PlantillasDeNotificacion.para(op("TRANSFERENCIA", "COMPLETADA", ANA, LUIS, "120.00", "PEN", null));

        assertEquals(2, avisos.size());
        assertEquals("TRANSFERENCIA_ENVIADA", avisos.get(0).plantilla());
        assertEquals(ANA, avisos.get(0).clienteId());
        assertEquals("TRANSFERENCIA_RECIBIDA", avisos.get(1).plantilla());
        assertEquals(LUIS, avisos.get(1).clienteId());
    }

    @Test
    void unaTransferenciaEntreCuentasDelMismoClienteGeneraDosAvisosDistintos() {
        List<Notificacion> avisos = PlantillasDeNotificacion.para(op("TRANSFERENCIA", "COMPLETADA", ANA, ANA, "10", "PEN", null));

        assertEquals(2, avisos.size());
        assertEquals(2, avisos.stream().map(Notificacion::plantilla).distinct().count());
    }

    @Test
    void unaOperacionRechazadaAvisaAQuienLaPidioConElMotivo() {
        List<Notificacion> avisos = PlantillasDeNotificacion.para(
                op("TRANSFERENCIA", "RECHAZADA", ANA, LUIS, "60", "PEN", "Fondos insuficientes"));

        assertEquals(1, avisos.size());
        assertEquals(ANA, avisos.get(0).clienteId());
        assertEquals("OPERACION_RECHAZADA", avisos.get(0).plantilla());
        assertTrue(avisos.get(0).mensaje().contains("Fondos insuficientes"));
    }

    @Test
    void unDepositoRechazadoAvisaAlClienteDestinoPorqueNoHayClienteOrigen() {
        List<Notificacion> avisos = PlantillasDeNotificacion.para(op("DEPOSITO", "RECHAZADA", null, ANA, "10", "PEN", "Motivo"));

        assertEquals(1, avisos.size());
        assertEquals(ANA, avisos.get(0).clienteId());
    }

    @Test
    void losDolaresSeMuestranConSuSimbolo() {
        List<Notificacion> avisos = PlantillasDeNotificacion.para(op("DEPOSITO", "COMPLETADA", null, ANA, "75", "USD", null));

        assertTrue(avisos.get(0).mensaje().contains("US$ 75.00"));
    }

    @Test
    void sinClienteNoSeAvisaANadie() {
        assertTrue(PlantillasDeNotificacion.para(op("DEPOSITO", "COMPLETADA", null, null, "10", "PEN", null)).isEmpty());
    }

    @Test
    void unEstadoQueNoGeneraAvisosDevuelveListaVacia() {
        assertTrue(PlantillasDeNotificacion.para(op("DEPOSITO", "EN_PROCESO", null, ANA, "10", "PEN", null)).isEmpty());
    }

    @Test
    void unEventoIncompletoSeRechaza() {
        assertThrows(IllegalArgumentException.class, () -> new OperacionNotificable(EVENTO, "DEPOSITO", null, null, ANA,
                BigDecimal.TEN, "PEN", null));
    }

    @Test
    void unaConversionAvisaUnaSolaVezAlClienteDuenoDeLasDosCuentas() {
        List<Notificacion> avisos = PlantillasDeNotificacion.para(op("CONVERSION", "COMPLETADA", ANA, ANA, "376.50", "PEN", null));

        assertEquals(1, avisos.size());
        assertEquals("CONVERSION_REALIZADA", avisos.get(0).plantilla());
        assertTrue(avisos.get(0).mensaje().contains("S/ 376.50"));
    }

    @Test
    void unaTransferenciaAOtroBancoCompletadaAvisaAlClienteOrigen() {
        List<Notificacion> avisos = PlantillasDeNotificacion.para(op("INTERBANCARIA", "COMPLETADA", ANA, null, "50", "PEN", null));

        assertEquals(1, avisos.size());
        assertEquals("TRANSFERENCIA_INTERBANCARIA_ENVIADA", avisos.get(0).plantilla());
        assertTrue(avisos.get(0).mensaje().contains("S/ 50.00"));
    }

    @Test
    void unaOperacionReversadaAvisaQueElDineroSigueDisponible() {
        List<Notificacion> avisos = PlantillasDeNotificacion.para(
                op("INTERBANCARIA", "REVERSADA", ANA, null, "50", "PEN", "Cuenta destino inexistente"));

        assertEquals(1, avisos.size());
        assertEquals("OPERACION_REVERSADA", avisos.get(0).plantilla());
        assertTrue(avisos.get(0).mensaje().contains("sigue disponible"));
        assertTrue(avisos.get(0).mensaje().contains("Cuenta destino inexistente"));
    }
}
