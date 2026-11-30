package pe.fincore.account_service.domain.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class NumeroCuentaTest {

    @Test
    void aceptaExactamenteDoceDigitos() {
        assertEquals("000000000123", new NumeroCuenta("000000000123").valor());
    }

    @Test
    void rechazaOtrasLongitudes() {
        assertThrows(IllegalArgumentException.class, () -> new NumeroCuenta("12345678901"));
        assertThrows(IllegalArgumentException.class, () -> new NumeroCuenta("1234567890123"));
    }

    @Test
    void rechazaLetrasEspaciosYNulos() {
        assertThrows(IllegalArgumentException.class, () -> new NumeroCuenta("00000000012A"));
        assertThrows(IllegalArgumentException.class, () -> new NumeroCuenta(" 00000000123"));
        assertThrows(IllegalArgumentException.class, () -> new NumeroCuenta(null));
    }

    @Test
    void laSecuenciaSeCompletaConCerosAlaIzquierda() {
        assertEquals("000000000001", NumeroCuenta.desdeSecuencia(1).valor());
        assertEquals("000000012345", NumeroCuenta.desdeSecuencia(12345).valor());
        assertEquals("999999999999", NumeroCuenta.desdeSecuencia(999_999_999_999L).valor());
    }

    @Test
    void laSecuenciaRechazaCeroYNegativos() {
        assertThrows(IllegalArgumentException.class, () -> NumeroCuenta.desdeSecuencia(0));
        assertThrows(IllegalArgumentException.class, () -> NumeroCuenta.desdeSecuencia(-5));
    }

    @Test
    void laSecuenciaRechazaNumerosQueNoCabenEnDoceDigitos() {
        assertThrows(IllegalArgumentException.class, () -> NumeroCuenta.desdeSecuencia(1_000_000_000_000L));
    }
}
