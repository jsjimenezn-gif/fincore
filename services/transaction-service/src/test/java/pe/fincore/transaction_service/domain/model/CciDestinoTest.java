package pe.fincore.transaction_service.domain.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CciDestinoTest {

    @Test
    void aceptaVeinteDigitosYLosTresPrimerosSonElBanco() {
        CciDestino cci = new CciDestino("00200112345678901234");

        assertEquals("002", cci.codigoDeBanco());
        assertTrue(cci.esDeOtroBanco());
    }

    @Test
    void unCciDeNuestroBancoSeReconoce() {
        assertFalse(new CciDestino("99900112345678901234").esDeOtroBanco());
    }

    @Test
    void ignoraLosEspaciosAlrededor() {
        assertEquals("00200112345678901234", new CciDestino("  00200112345678901234 ").valor());
    }

    @Test
    void rechazaLongitudesIncorrectas() {
        assertThrows(IllegalArgumentException.class, () -> new CciDestino("0020011234567890123"));
        assertThrows(IllegalArgumentException.class, () -> new CciDestino("002001123456789012345"));
        assertThrows(IllegalArgumentException.class, () -> new CciDestino(""));
    }

    @Test
    void rechazaLetrasYValoresNulos() {
        assertThrows(IllegalArgumentException.class, () -> new CciDestino("0020011234567890123A"));
        assertThrows(IllegalArgumentException.class, () -> new CciDestino(null));
    }
}
