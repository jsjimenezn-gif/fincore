package pe.fincore.account_service.domain.model;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CuentaTest {

    private static final UUID CLIENTE = UUID.randomUUID();
    private static final NumeroCuenta NUMERO = NumeroCuenta.desdeSecuencia(7);

    private Cuenta nuevaCuenta() {
        return Cuenta.abrir(CLIENTE, TipoCuenta.AHORRO, Moneda.PEN, NUMERO);
    }

    private Cuenta cuentaCerrada() {
        return Cuenta.reconstituir(UUID.randomUUID(), CLIENTE, TipoCuenta.AHORRO, Moneda.PEN, NUMERO,
                Cci.generarPara(NUMERO), EstadoCuenta.CERRADA, null, 3L);
    }

    @Test
    void abrirCreaUnaCuentaActivaConSuCciYSinVersion() {
        Cuenta cuenta = nuevaCuenta();

        assertEquals(EstadoCuenta.ACTIVA, cuenta.estado());
        assertEquals(Cci.generarPara(NUMERO), cuenta.cci());
        assertEquals(CLIENTE, cuenta.clienteId());
        assertEquals(Moneda.PEN, cuenta.moneda());
        assertNull(cuenta.version());
        assertNull(cuenta.motivoBloqueo());
    }

    @Test
    void abrirExigeTodosLosDatos() {
        assertThrows(IllegalArgumentException.class, () -> Cuenta.abrir(null, TipoCuenta.AHORRO, Moneda.PEN, NUMERO));
        assertThrows(IllegalArgumentException.class, () -> Cuenta.abrir(CLIENTE, null, Moneda.PEN, NUMERO));
        assertThrows(IllegalArgumentException.class, () -> Cuenta.abrir(CLIENTE, TipoCuenta.AHORRO, null, NUMERO));
        assertThrows(IllegalArgumentException.class, () -> Cuenta.abrir(CLIENTE, TipoCuenta.AHORRO, Moneda.PEN, null));
    }

    @Test
    void bloquearPoneLaCuentaEnBloqueadaConSuMotivo() {
        Cuenta cuenta = nuevaCuenta();

        cuenta.bloquear("Sospecha de fraude");

        assertEquals(EstadoCuenta.BLOQUEADA, cuenta.estado());
        assertEquals("Sospecha de fraude", cuenta.motivoBloqueo());
    }

    @Test
    void bloquearExigeUnMotivo() {
        Cuenta cuenta = nuevaCuenta();

        assertThrows(IllegalArgumentException.class, () -> cuenta.bloquear(" "));
        assertThrows(IllegalArgumentException.class, () -> cuenta.bloquear(null));
        assertEquals(EstadoCuenta.ACTIVA, cuenta.estado());
    }

    @Test
    void elMotivoSeLimpiaYTieneUnMaximo() {
        Cuenta cuenta = nuevaCuenta();

        cuenta.bloquear("  Pedido   del   cliente ");
        assertEquals("Pedido del cliente", cuenta.motivoBloqueo());

        Cuenta otra = nuevaCuenta();
        assertThrows(IllegalArgumentException.class, () -> otra.bloquear("a".repeat(201)));
    }

    @Test
    void bloquearUnaCuentaYaBloqueadaConservaElPrimerMotivo() {
        Cuenta cuenta = nuevaCuenta();
        cuenta.bloquear("Primer motivo");

        cuenta.bloquear("Segundo motivo");

        assertEquals("Primer motivo", cuenta.motivoBloqueo());
    }

    @Test
    void desbloquearVuelveAActivaYBorraElMotivo() {
        Cuenta cuenta = nuevaCuenta();
        cuenta.bloquear("Revisión");

        cuenta.desbloquear();

        assertEquals(EstadoCuenta.ACTIVA, cuenta.estado());
        assertNull(cuenta.motivoBloqueo());
    }

    @Test
    void desbloquearUnaCuentaActivaNoHaceNada() {
        Cuenta cuenta = nuevaCuenta();

        cuenta.desbloquear();

        assertEquals(EstadoCuenta.ACTIVA, cuenta.estado());
    }

    @Test
    void unaCuentaCerradaNoSeBloquea() {
        assertThrows(CuentaCerradaException.class, () -> cuentaCerrada().bloquear("Motivo"));
    }

    @Test
    void unaCuentaCerradaNoSeDesbloquea() {
        assertThrows(CuentaCerradaException.class, () -> cuentaCerrada().desbloquear());
    }

    @Test
    void soloUnaCuentaActivaPuedeOperar() {
        Cuenta cuenta = nuevaCuenta();
        assertTrue(cuenta.puedeOperar());

        cuenta.bloquear("Revisión");
        assertFalse(cuenta.puedeOperar());

        assertFalse(cuentaCerrada().puedeOperar());
    }

    @Test
    void reconstituirConservaElEstadoGuardado() {
        UUID id = UUID.randomUUID();

        Cuenta cuenta = Cuenta.reconstituir(id, CLIENTE, TipoCuenta.CORRIENTE, Moneda.USD, NUMERO,
                Cci.generarPara(NUMERO), EstadoCuenta.BLOQUEADA, "Revisión", 5L);

        assertEquals(id, cuenta.id());
        assertEquals(TipoCuenta.CORRIENTE, cuenta.tipo());
        assertEquals(Moneda.USD, cuenta.moneda());
        assertEquals(EstadoCuenta.BLOQUEADA, cuenta.estado());
        assertEquals("Revisión", cuenta.motivoBloqueo());
        assertEquals(5L, cuenta.version());
    }

    @Test
    void reconstituirExigeLosDatosObligatorios() {
        Cci cci = Cci.generarPara(NUMERO);
        assertThrows(IllegalArgumentException.class, () -> Cuenta.reconstituir(
                null, CLIENTE, TipoCuenta.AHORRO, Moneda.PEN, NUMERO, cci, EstadoCuenta.ACTIVA, null, 0L));
        assertThrows(IllegalArgumentException.class, () -> Cuenta.reconstituir(
                UUID.randomUUID(), CLIENTE, TipoCuenta.AHORRO, Moneda.PEN, NUMERO, null, EstadoCuenta.ACTIVA, null, 0L));
        assertThrows(IllegalArgumentException.class, () -> Cuenta.reconstituir(
                UUID.randomUUID(), CLIENTE, TipoCuenta.AHORRO, Moneda.PEN, NUMERO, cci, null, null, 0L));
    }
}
