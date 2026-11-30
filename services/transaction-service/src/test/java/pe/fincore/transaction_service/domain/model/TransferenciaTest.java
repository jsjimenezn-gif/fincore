package pe.fincore.transaction_service.domain.model;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TransferenciaTest {

    private static final UUID USUARIO = UUID.randomUUID();
    private static final UUID ORIGEN = UUID.randomUUID();
    private static final UUID DESTINO = UUID.randomUUID();
    private static final Dinero MONTO = Dinero.de("120.00", Moneda.PEN);

    private Transferencia nueva() {
        return Transferencia.iniciar(USUARIO, TipoOperacion.TRANSFERENCIA, ORIGEN, DESTINO, MONTO);
    }

    @Test
    void unaTransferenciaNuevaEstaPendienteYSinVersion() {
        Transferencia transferencia = nueva();

        assertEquals(EstadoTransferencia.PENDIENTE, transferencia.estado());
        assertNull(transferencia.version());
        assertNull(transferencia.motivo());
        assertFalse(transferencia.esFinal());
    }

    @Test
    void exigeTodosLosDatos() {
        assertThrows(IllegalArgumentException.class,
                () -> Transferencia.iniciar(null, TipoOperacion.TRANSFERENCIA, ORIGEN, DESTINO, MONTO));
        assertThrows(IllegalArgumentException.class,
                () -> Transferencia.iniciar(USUARIO, null, ORIGEN, DESTINO, MONTO));
        assertThrows(IllegalArgumentException.class,
                () -> Transferencia.iniciar(USUARIO, TipoOperacion.TRANSFERENCIA, null, DESTINO, MONTO));
        assertThrows(IllegalArgumentException.class,
                () -> Transferencia.iniciar(USUARIO, TipoOperacion.TRANSFERENCIA, ORIGEN, null, MONTO));
        assertThrows(IllegalArgumentException.class,
                () -> Transferencia.iniciar(USUARIO, TipoOperacion.TRANSFERENCIA, ORIGEN, DESTINO, null));
    }

    @Test
    void rechazaMismaCuentaYMontoCero() {
        assertThrows(IllegalArgumentException.class,
                () -> Transferencia.iniciar(USUARIO, TipoOperacion.TRANSFERENCIA, ORIGEN, ORIGEN, MONTO));
        assertThrows(IllegalArgumentException.class,
                () -> Transferencia.iniciar(USUARIO, TipoOperacion.TRANSFERENCIA, ORIGEN, DESTINO,
                        Dinero.cero(Moneda.PEN)));
    }

    @Test
    void unaTransferenciaPendientePuedeCompletarse() {
        Transferencia transferencia = nueva();

        transferencia.completar();

        assertEquals(EstadoTransferencia.COMPLETADA, transferencia.estado());
        assertTrue(transferencia.esFinal());
    }

    @Test
    void rechazarExigeUnMotivoYLoLimpia() {
        Transferencia transferencia = nueva();
        assertThrows(IllegalArgumentException.class, () -> transferencia.rechazar(" "));
        assertEquals(EstadoTransferencia.PENDIENTE, transferencia.estado());

        transferencia.rechazar("  Fondos   insuficientes ");

        assertEquals(EstadoTransferencia.RECHAZADA, transferencia.estado());
        assertEquals("Fondos insuficientes", transferencia.motivo());
    }

    @Test
    void unErrorTecnicoLaDejaFallida() {
        Transferencia transferencia = nueva();

        transferencia.fallar("Error inesperado");

        assertEquals(EstadoTransferencia.FALLIDA, transferencia.estado());
        assertTrue(transferencia.esFinal());
    }

    @Test
    void losEstadosFinalesSonDefinitivos() {
        Transferencia rechazada = nueva();
        rechazada.rechazar("Motivo");
        Transferencia completada = nueva();
        completada.completar();

        assertThrows(TransicionInvalidaException.class, rechazada::completar);
        assertThrows(TransicionInvalidaException.class, () -> completada.rechazar("Motivo"));
        assertThrows(TransicionInvalidaException.class, () -> completada.revertir("Motivo"));
        assertEquals(EstadoTransferencia.RECHAZADA, rechazada.estado());
    }

    @Test
    void unaTransferenciaAOtraEntidadPasaPorEnProcesoYSeCompleta() {
        Transferencia transferencia = nueva();

        transferencia.iniciarEnvioExterno();
        assertEquals(EstadoTransferencia.EN_PROCESO, transferencia.estado());
        assertFalse(transferencia.esFinal());

        transferencia.completar();
        assertEquals(EstadoTransferencia.COMPLETADA, transferencia.estado());
    }

    @Test
    void unaTransferenciaEnProcesoPuedeRevertirseDevolviendoElDinero() {
        Transferencia transferencia = nueva();
        transferencia.iniciarEnvioExterno();

        transferencia.revertir("La otra entidad rechazó la operación");

        assertEquals(EstadoTransferencia.REVERSADA, transferencia.estado());
        assertTrue(transferencia.esFinal());
    }

    @Test
    void soloUnaTransferenciaEnProcesoPuedeRevertirse() {
        assertThrows(TransicionInvalidaException.class, () -> nueva().revertir("Motivo"));
    }

    @Test
    void unaTransferenciaEnProcesoNoPuedeRechazarseNiFallar() {
        Transferencia transferencia = nueva();
        transferencia.iniciarEnvioExterno();

        assertThrows(TransicionInvalidaException.class, () -> transferencia.rechazar("Motivo"));
        assertThrows(TransicionInvalidaException.class, () -> transferencia.fallar("Motivo"));
        assertEquals(EstadoTransferencia.EN_PROCESO, transferencia.estado());
    }

    @Test
    void reconstituirConservaElEstadoGuardado() {
        UUID id = UUID.randomUUID();

        Transferencia transferencia = Transferencia.reconstituir(id, USUARIO, TipoOperacion.DEPOSITO, ORIGEN, DESTINO,
                MONTO, EstadoTransferencia.COMPLETADA, null, 3L);

        assertEquals(id, transferencia.id());
        assertEquals(TipoOperacion.DEPOSITO, transferencia.tipo());
        assertEquals(EstadoTransferencia.COMPLETADA, transferencia.estado());
        assertEquals(3L, transferencia.version());
    }
}
