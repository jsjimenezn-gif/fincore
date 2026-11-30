package pe.fincore.customer_service.domain.model;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CorreoTest {

    @Test
    void seNormalizaAMinusculasYSinEspacios() {
        assertEquals("ana@correo.pe", new Correo("  Ana@Correo.PE ").valor());
    }

    @Test
    void rechazaUnCorreoSinArrobaODominio() {
        assertThrows(IllegalArgumentException.class, () -> new Correo("ana.correo.pe"));
        assertThrows(IllegalArgumentException.class, () -> new Correo("ana@correo"));
        assertThrows(IllegalArgumentException.class, () -> new Correo("@correo.pe"));
    }

    @Test
    void rechazaCorreosVaciosONulos() {
        assertThrows(IllegalArgumentException.class, () -> new Correo(" "));
        assertThrows(IllegalArgumentException.class, () -> new Correo(null));
    }

    @Test
    void rechazaCorreosDemasiadoLargos() {
        String largo = "a".repeat(120) + "@correo.pe";
        assertThrows(IllegalArgumentException.class, () -> new Correo(largo));
    }

    @Test
    void aceptaDominiosConVariosNiveles() {
        assertEquals("ana@mail.empresa.com.pe", new Correo("Ana@Mail.Empresa.com.pe").valor());
    }

    @Test
    void rechazaPuntosConsecutivosYPuntosAlInicioOAlFinalDelDominio() {
        assertThrows(IllegalArgumentException.class, () -> new Correo("ana@correo..pe"));
        assertThrows(IllegalArgumentException.class, () -> new Correo("ana@.correo.pe"));
        assertThrows(IllegalArgumentException.class, () -> new Correo("ana@correo.pe."));
        assertThrows(IllegalArgumentException.class, () -> new Correo("ana@correo."));
    }

    @Test
    void unTextoMalintencionadoSeRechazaRapidoSinColgarElSistema() {
        String ataque = "a@" + "a.".repeat(55);

        long inicio = System.nanoTime();
        assertThrows(IllegalArgumentException.class, () -> new Correo(ataque));
        long milisegundos = Duration.ofNanos(System.nanoTime() - inicio).toMillis();

        assertTrue(milisegundos < 500, "El rechazo tardó " + milisegundos + " ms: la expresión no es lineal");
    }
}
