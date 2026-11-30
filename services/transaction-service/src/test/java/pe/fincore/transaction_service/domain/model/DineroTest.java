package pe.fincore.transaction_service.domain.model;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DineroTest {

    private static Dinero soles(String monto) {
        return Dinero.de(monto, Moneda.PEN);
    }

    @Test
    void siempreSeGuardaConDosDecimales() {
        assertEquals(new BigDecimal("10.00"), soles("10").monto());
        assertEquals(new BigDecimal("10.50"), soles("10.5").monto());
    }

    @Test
    void dosMontosIgualesSonIgualesAunqueSeEscribanDistinto() {
        assertEquals(soles("10"), soles("10.00"));
        assertEquals(soles("10"), soles("10.0"));
    }

    @Test
    void rechazaMasDeDosDecimalesEnLugarDeRedondear() {
        assertThrows(IllegalArgumentException.class, () -> soles("10.001"));
        assertThrows(IllegalArgumentException.class, () -> soles("0.005"));
    }

    @Test
    void rechazaMontosNegativos() {
        assertThrows(IllegalArgumentException.class, () -> soles("-0.01"));
    }

    @Test
    void rechazaDatosNulos() {
        assertThrows(IllegalArgumentException.class, () -> new Dinero(null, Moneda.PEN));
        assertThrows(IllegalArgumentException.class, () -> new Dinero(BigDecimal.ONE, null));
    }

    @Test
    void sumaMontosDeLaMismaMoneda() {
        assertEquals(soles("30.25"), soles("10.10").sumar(soles("20.15")));
    }

    @Test
    void restaMontosDeLaMismaMoneda() {
        assertEquals(soles("5.00"), soles("20.00").restar(soles("15.00")));
    }

    @Test
    void noSePuedeRestarMasDeLoQueHay() {
        assertThrows(IllegalArgumentException.class, () -> soles("1.00").restar(soles("1.01")));
    }

    @Test
    void noSeMezclanMonedasDistintas() {
        Dinero dolares = Dinero.de("10", Moneda.USD);

        assertThrows(IllegalArgumentException.class, () -> soles("10").sumar(dolares));
        assertThrows(IllegalArgumentException.class, () -> soles("10").restar(dolares));
        assertThrows(IllegalArgumentException.class, () -> soles("10").compareTo(dolares));
    }

    @Test
    void comparaMontos() {
        assertTrue(soles("10.01").esMayorQue(soles("10.00")));
        assertTrue(soles("9.99").esMenorQue(soles("10.00")));
        assertFalse(soles("10.00").esMayorQue(soles("10.00")));
    }

    @Test
    void reconoceElCero() {
        assertTrue(Dinero.cero(Moneda.USD).esCero());
        assertFalse(Dinero.cero(Moneda.USD).esMayorQueCero());
        assertTrue(soles("0.01").esMayorQueCero());
    }

    @Test
    void sumarDecimalesNoPierdeCentavos() {
        Dinero total = Dinero.cero(Moneda.PEN);
        for (int i = 0; i < 10; i++) {
            total = total.sumar(soles("0.10"));
        }

        assertEquals(soles("1.00"), total);
    }
}
