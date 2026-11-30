package pe.fincore.transaction_service.domain.model;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CuentaLedgerReservaTest {

    private static Dinero soles(String monto) {
        return Dinero.de(monto, Moneda.PEN);
    }

    private CuentaLedger clienteConSaldo(String saldo) {
        CuentaLedger cuenta = CuentaLedger.abrirDeCliente(UUID.randomUUID(), Moneda.PEN);
        cuenta.acreditar(soles(saldo));
        return cuenta;
    }

    @Test
    void reservarApartaElDineroSinSacarloDelSaldo() {
        CuentaLedger cuenta = clienteConSaldo("100.00");

        cuenta.reservar(soles("30.00"));

        assertEquals(soles("100.00"), cuenta.saldoContable());
        assertEquals(soles("30.00"), cuenta.saldoReservado());
        assertEquals(soles("70.00"), cuenta.saldoDisponible());
    }

    @Test
    void noSePuedeReservarMasDeLoDisponible() {
        CuentaLedger cuenta = clienteConSaldo("100.00");

        assertThrows(FondosInsuficientesException.class, () -> cuenta.reservar(soles("100.01")));

        assertEquals(soles("0.00"), cuenta.saldoReservado());
    }

    @Test
    void loReservadoNoSePuedeGastarEnOtraOperacion() {
        CuentaLedger cuenta = clienteConSaldo("100.00");
        cuenta.reservar(soles("80.00"));

        assertThrows(FondosInsuficientesException.class, () -> cuenta.debitar(soles("30.00")));
        assertThrows(FondosInsuficientesException.class, () -> cuenta.reservar(soles("30.00")));
    }

    @Test
    void liberarLaReservaDevuelveElDineroAlDisponible() {
        CuentaLedger cuenta = clienteConSaldo("100.00");
        cuenta.reservar(soles("40.00"));

        cuenta.liberarReserva(soles("40.00"));

        assertEquals(soles("100.00"), cuenta.saldoDisponible());
        assertEquals(soles("0.00"), cuenta.saldoReservado());
    }

    @Test
    void confirmarLaReservaHaceQueElDineroSalgaDeLaCuenta() {
        CuentaLedger cuenta = clienteConSaldo("100.00");
        cuenta.reservar(soles("40.00"));

        cuenta.confirmarReserva(soles("40.00"));

        assertEquals(soles("60.00"), cuenta.saldoContable());
        assertEquals(soles("0.00"), cuenta.saldoReservado());
        assertEquals(soles("60.00"), cuenta.saldoDisponible());
    }

    @Test
    void noSePuedeLiberarNiConfirmarMasDeLoReservado() {
        CuentaLedger cuenta = clienteConSaldo("100.00");
        cuenta.reservar(soles("10.00"));

        assertThrows(IllegalArgumentException.class, () -> cuenta.liberarReserva(soles("10.01")));
        assertThrows(IllegalArgumentException.class, () -> cuenta.confirmarReserva(soles("10.01")));
        assertEquals(soles("10.00"), cuenta.saldoReservado());
        assertEquals(soles("100.00"), cuenta.saldoContable());
    }

    @Test
    void lasCuentasDelBancoNoAdmitenReservas() {
        CuentaLedger caja = CuentaLedger.abrirDelBanco(UUID.randomUUID(), Moneda.PEN);
        caja.debitar(soles("100.00"));

        assertThrows(IllegalArgumentException.class, () -> caja.reservar(soles("10.00")));
    }

    @Test
    void elMontoDeUnaReservaDebeSerValido() {
        CuentaLedger cuenta = clienteConSaldo("100.00");

        assertThrows(IllegalArgumentException.class, () -> cuenta.reservar(Dinero.cero(Moneda.PEN)));
        assertThrows(IllegalArgumentException.class, () -> cuenta.reservar(Dinero.de("10", Moneda.USD)));
    }
}
