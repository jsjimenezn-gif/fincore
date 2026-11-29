package pe.fincore.auth_service.infrastructure.security;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BCryptPasswordHasherTest {

    // Costo 4 solo en pruebas, para que corran rápido. En producción se usa un costo mayor.
    private final BCryptPasswordHasher hasher = new BCryptPasswordHasher(4);

    @Test
    void elHashNoEsLaClaveEnClaro() {
        String hash = hasher.hashear("MiClave-123");

        assertNotEquals("MiClave-123", hash);
        assertTrue(hash.startsWith("$2"));
    }

    @Test
    void coincideConLaClaveCorrecta() {
        String hash = hasher.hashear("MiClave-123");

        assertTrue(hasher.coincide("MiClave-123", hash));
    }

    @Test
    void noCoincideConUnaClaveIncorrecta() {
        String hash = hasher.hashear("MiClave-123");

        assertFalse(hasher.coincide("otra-clave", hash));
    }

    @Test
    void dosHashesDeLaMismaClaveSonDistintosPorLaSal() {
        String primero = hasher.hashear("MiClave-123");
        String segundo = hasher.hashear("MiClave-123");

        assertNotEquals(primero, segundo);
        assertTrue(hasher.coincide("MiClave-123", primero));
        assertTrue(hasher.coincide("MiClave-123", segundo));
    }

    @Test
    void elHashCabeEnLaColumnaDeLaBaseDeDatos() {
        String hash = hasher.hashear("MiClave-123");

        assertTrue(hash.length() <= 100);
    }

    @Test
    void conUnHashInvalidoNoCoincideYNoLanzaError() {
        assertFalse(hasher.coincide("MiClave-123", "esto-no-es-un-hash"));
    }
}
