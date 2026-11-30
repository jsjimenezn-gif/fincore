package pe.fincore.transaction_service.domain.model;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CuentaLedgerTest {

    private static Dinero soles(String monto) {
        return Dinero.de(monto, Moneda.PEN);
    }

    private CuentaLedger clienteConSaldo(String saldo) {
        CuentaLedger cuenta = CuentaLedger.abrirDeCliente(UUID.randomUUID(), Moneda.PEN);
        cuenta.acreditar(soles(saldo));
        return cuenta;
    }

    @Test
    void unaCuentaNuevaEmpiezaConSaldoCeroYSinVersion() {
        CuentaLedger cuenta = CuentaLedger.abrirDeCliente(UUID.randomUUID(), Moneda.PEN);

        assertEquals(Dinero.cero(Moneda.PEN), cuenta.saldoContable());
        assertEquals(Dinero.cero(Moneda.PEN), cuenta.saldoDisponible());
        assertNull(cuenta.version());
    }

    @Test
    void acreditarEnUnaCuentaDeClienteSumaYDebitarResta() {
        CuentaLedger cuenta = clienteConSaldo("100.00");

        cuenta.debitar(soles("30.50"));

        assertEquals(soles("69.50"), cuenta.saldoContable());
    }

    @Test
    void debitarSinFondosLanzaYNoCambiaElSaldo() {
        CuentaLedger cuenta = clienteConSaldo("50.00");

        assertThrows(FondosInsuficientesException.class, () -> cuenta.debitar(soles("50.01")));

        assertEquals(soles("50.00"), cuenta.saldoContable());
    }

    @Test
    void sePuedeDebitarTodoElSaldoDisponible() {
        CuentaLedger cuenta = clienteConSaldo("50.00");

        cuenta.debitar(soles("50.00"));

        assertEquals(Dinero.cero(Moneda.PEN), cuenta.saldoContable());
    }

    @Test
    void elDisponibleDescuentaLoReservado() {
        CuentaLedger cuenta = CuentaLedger.reconstituir(UUID.randomUUID(), Moneda.PEN, Naturaleza.ACREEDORA,
                soles("100.00"), soles("30.00"), 1L);

        assertEquals(soles("70.00"), cuenta.saldoDisponible());
    }

    @Test
    void nuncaSePuedeDebitarLoQueEstaReservado() {
        CuentaLedger cuenta = CuentaLedger.reconstituir(UUID.randomUUID(), Moneda.PEN, Naturaleza.ACREEDORA,
                soles("100.00"), soles("30.00"), 1L);

        assertThrows(FondosInsuficientesException.class, () -> cuenta.debitar(soles("70.01")));
        cuenta.debitar(soles("70.00"));

        assertEquals(soles("30.00"), cuenta.saldoContable());
    }

    @Test
    void rechazaMontosEnOtraMonedaOIguales0() {
        CuentaLedger cuenta = clienteConSaldo("100.00");

        assertThrows(IllegalArgumentException.class, () -> cuenta.debitar(Dinero.de("1", Moneda.USD)));
        assertThrows(IllegalArgumentException.class, () -> cuenta.acreditar(Dinero.de("1", Moneda.USD)));
        assertThrows(IllegalArgumentException.class, () -> cuenta.debitar(Dinero.cero(Moneda.PEN)));
        assertThrows(IllegalArgumentException.class, () -> cuenta.acreditar(Dinero.cero(Moneda.PEN)));
    }

    @Test
    void enLaCajaDelBancoUnDebitoSumaYUnCreditoResta() {
        CuentaLedger caja = CuentaLedger.abrirDelBanco(UUID.randomUUID(), Moneda.PEN);

        caja.debitar(soles("500.00"));
        assertEquals(soles("500.00"), caja.saldoContable());

        caja.acreditar(soles("200.00"));
        assertEquals(soles("300.00"), caja.saldoContable());
    }

    @Test
    void laCajaNoPuedePagarMasEfectivoDelQueTiene() {
        CuentaLedger caja = CuentaLedger.abrirDelBanco(UUID.randomUUID(), Moneda.PEN);
        caja.debitar(soles("100.00"));

        assertThrows(FondosInsuficientesException.class, () -> caja.acreditar(soles("100.01")));

        assertEquals(soles("100.00"), caja.saldoContable());
    }

    @Test
    void laCajaPuedeRecibirDebitosSinLimite() {
        CuentaLedger caja = CuentaLedger.abrirDelBanco(UUID.randomUUID(), Moneda.PEN);

        caja.debitar(soles("999999999.99"));

        assertEquals(soles("999999999.99"), caja.saldoContable());
    }

    @Test
    void reconstituirNoAceptaReservadoMayorQueElSaldo() {
        assertThrows(IllegalArgumentException.class, () -> CuentaLedger.reconstituir(UUID.randomUUID(), Moneda.PEN,
                Naturaleza.ACREEDORA, soles("10.00"), soles("10.01"), 0L));
    }

    @Test
    void reconstituirExigeSaldosEnLaMonedaDeLaCuenta() {
        assertThrows(IllegalArgumentException.class, () -> CuentaLedger.reconstituir(UUID.randomUUID(), Moneda.PEN,
                Naturaleza.ACREEDORA, Dinero.de("10", Moneda.USD), Dinero.cero(Moneda.PEN), 0L));
    }

    @Test
    void reconstituirConservaElEstadoGuardado() {
        UUID id = UUID.randomUUID();

        CuentaLedger cuenta = CuentaLedger.reconstituir(id, Moneda.USD, Naturaleza.DEUDORA,
                Dinero.de("40", Moneda.USD), Dinero.cero(Moneda.USD), 8L);

        assertEquals(id, cuenta.cuentaId());
        assertEquals(Naturaleza.DEUDORA, cuenta.naturaleza());
        assertEquals(Dinero.de("40", Moneda.USD), cuenta.saldoContable());
        assertEquals(8L, cuenta.version());
    }
}
