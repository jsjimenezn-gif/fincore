package pe.fincore.transaction_service.domain.model;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class LibroContableTest {

    private static Dinero soles(String monto) {
        return Dinero.de(monto, Moneda.PEN);
    }

    private CuentaLedger cliente(String saldo) {
        CuentaLedger cuenta = CuentaLedger.abrirDeCliente(UUID.randomUUID(), Moneda.PEN);
        if (!saldo.equals("0")) {
            cuenta.acreditar(soles(saldo));
        }
        return cuenta;
    }

    @Test
    void unaTransferenciaRestaDelOrigenYSumaAlDestino() {
        CuentaLedger ana = cliente("500.00");
        CuentaLedger luis = cliente("100.00");

        LibroContable.mover(ana, luis, soles("120.00"));

        assertEquals(soles("380.00"), ana.saldoContable());
        assertEquals(soles("220.00"), luis.saldoContable());
    }

    @Test
    void dejaUnDebitoYUnCreditoPorElMismoMonto() {
        CuentaLedger ana = cliente("500.00");
        CuentaLedger luis = cliente("0");

        List<AsientoContable> asientos = LibroContable.mover(ana, luis, soles("120.00"));

        assertEquals(2, asientos.size());
        assertEquals(new AsientoContable(ana.cuentaId(), TipoAsiento.DEBITO, soles("120.00")), asientos.get(0));
        assertEquals(new AsientoContable(luis.cuentaId(), TipoAsiento.CREDITO, soles("120.00")), asientos.get(1));
    }

    @Test
    void elDineroDeAnaYLuisJuntosNoCambiaAlTransferirse() {
        CuentaLedger ana = cliente("500.00");
        CuentaLedger luis = cliente("100.00");
        Dinero antes = ana.saldoContable().sumar(luis.saldoContable());

        LibroContable.mover(ana, luis, soles("333.33"));

        assertEquals(antes, ana.saldoContable().sumar(luis.saldoContable()));
    }

    @Test
    void sinFondosNoSeModificaNingunaCuenta() {
        CuentaLedger ana = cliente("50.00");
        CuentaLedger luis = cliente("10.00");

        assertThrows(FondosInsuficientesException.class, () -> LibroContable.mover(ana, luis, soles("50.01")));

        assertEquals(soles("50.00"), ana.saldoContable());
        assertEquals(soles("10.00"), luis.saldoContable());
    }

    @Test
    void noSePuedeTransferirALaMismaCuenta() {
        CuentaLedger ana = cliente("50.00");

        assertThrows(IllegalArgumentException.class, () -> LibroContable.mover(ana, ana, soles("1.00")));
    }

    @Test
    void noSeMuevenMontosEnOtraMonedaNiMontosCero() {
        CuentaLedger ana = cliente("50.00");
        CuentaLedger luis = cliente("0");

        assertThrows(IllegalArgumentException.class, () -> LibroContable.mover(ana, luis, Dinero.de("1", Moneda.USD)));
        assertThrows(IllegalArgumentException.class, () -> LibroContable.mover(ana, luis, Dinero.cero(Moneda.PEN)));
    }

    @Test
    void noSeMezclanCuentasDeMonedasDistintas() {
        CuentaLedger enSoles = cliente("50.00");
        CuentaLedger enDolares = CuentaLedger.abrirDeCliente(UUID.randomUUID(), Moneda.USD);

        assertThrows(IllegalArgumentException.class, () -> LibroContable.mover(enSoles, enDolares, soles("1.00")));
    }

    @Test
    void unDepositoMueveDineroDeLaCajaAlClienteYAmbosAumentan() {
        CuentaLedger caja = CuentaLedger.abrirDelBanco(UUID.randomUUID(), Moneda.PEN);
        CuentaLedger ana = cliente("0");

        LibroContable.mover(caja, ana, soles("500.00"));

        assertEquals(soles("500.00"), caja.saldoContable());
        assertEquals(soles("500.00"), ana.saldoContable());
    }

    @Test
    void unRetiroMueveDineroDelClienteALaCajaYAmbosDisminuyen() {
        CuentaLedger caja = CuentaLedger.abrirDelBanco(UUID.randomUUID(), Moneda.PEN);
        CuentaLedger ana = cliente("0");
        LibroContable.mover(caja, ana, soles("500.00"));

        LibroContable.mover(ana, caja, soles("200.00"));

        assertEquals(soles("300.00"), caja.saldoContable());
        assertEquals(soles("300.00"), ana.saldoContable());
    }

    @Test
    void siLaCajaNoTieneEfectivoElRetiroFallaYNadaCambia() {
        CuentaLedger caja = CuentaLedger.abrirDelBanco(UUID.randomUUID(), Moneda.PEN);
        CuentaLedger ana = cliente("100.00");

        assertThrows(FondosInsuficientesException.class, () -> LibroContable.mover(ana, caja, soles("50.00")));

        assertEquals(soles("100.00"), ana.saldoContable());
        assertEquals(Dinero.cero(Moneda.PEN), caja.saldoContable());
    }
}
