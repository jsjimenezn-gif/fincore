package pe.fincore.account_service.domain.model;

import org.junit.jupiter.api.Test;

import java.math.BigInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CciTest {

    private static final NumeroCuenta NUMERO = NumeroCuenta.desdeSecuencia(42);

    @Test
    void elCciGeneradoTieneVeinteDigitosYEmpiezaConEntidadYOficina() {
        Cci cci = Cci.generarPara(NUMERO);

        assertEquals(20, cci.valor().length());
        assertTrue(cci.valor().startsWith("999001"));
    }

    @Test
    void elCciContieneElNumeroDeCuentaYSePuedeRecuperar() {
        Cci cci = Cci.generarPara(NUMERO);

        assertEquals(NUMERO.valor(), cci.numeroDeCuenta());
    }

    @Test
    void elMismoNumeroDaSiempreElMismoCci() {
        assertEquals(Cci.generarPara(NUMERO), Cci.generarPara(NumeroCuenta.desdeSecuencia(42)));
    }

    @Test
    void numerosDistintosDanCcisDistintos() {
        assertNotEquals(Cci.generarPara(NumeroCuenta.desdeSecuencia(1)), Cci.generarPara(NumeroCuenta.desdeSecuencia(2)));
    }

    @Test
    void losDigitosDeControlCumplenLaReglaDelResto97() {
        for (long secuencia : new long[]{1, 2, 42, 987_654, 999_999_999_999L}) {
            Cci cci = Cci.generarPara(NumeroCuenta.desdeSecuencia(secuencia));

            // Con la regla simplificada, el número completo de 20 dígitos siempre deja resto 1 al dividirlo entre 97.
            assertEquals(BigInteger.ONE, new BigInteger(cci.valor()).mod(BigInteger.valueOf(97)));
        }
    }

    @Test
    void soloAceptaExactamenteVeinteDigitos() {
        assertThrows(IllegalArgumentException.class, () -> new Cci("1234567890123456789"));
        assertThrows(IllegalArgumentException.class, () -> new Cci("123456789012345678901"));
        assertThrows(IllegalArgumentException.class, () -> new Cci("1234567890123456789A"));
        assertThrows(IllegalArgumentException.class, () -> new Cci(null));
    }

    @Test
    void distingueUnCciPropioDeUnoDeOtraEntidad() {
        assertTrue(Cci.generarPara(NUMERO).esDeNuestraEntidad());
        assertFalse(new Cci("00212345678901234567").esDeNuestraEntidad());
    }
}
