package pe.fincore.transaction_service.domain.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ClaveIdempotenciaTest {

    @Test
    void aceptaUnIdentificadorUnico() {
        assertEquals("3f2a9c1e-77b0-4d1a", new ClaveIdempotencia("3f2a9c1e-77b0-4d1a").valor());
    }

    @Test
    void ignoraLosEspaciosAlrededor() {
        assertEquals("clave-12345", new ClaveIdempotencia("  clave-12345  ").valor());
    }

    @Test
    void rechazaClavesMuyCortasOMuyLargas() {
        assertThrows(IllegalArgumentException.class, () -> new ClaveIdempotencia("corta"));
        assertThrows(IllegalArgumentException.class, () -> new ClaveIdempotencia("a".repeat(65)));
    }

    @Test
    void rechazaCaracteresRaros() {
        assertThrows(IllegalArgumentException.class, () -> new ClaveIdempotencia("clave con espacios"));
        assertThrows(IllegalArgumentException.class, () -> new ClaveIdempotencia("clave;drop-table"));
        assertThrows(IllegalArgumentException.class, () -> new ClaveIdempotencia(null));
    }
}
