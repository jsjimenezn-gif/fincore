package pe.fincore.customer_service.domain.model;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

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

        assertTimeoutPreemptively(Duration.ofMillis(500),
                () -> assertThrows(IllegalArgumentException.class, () -> new Correo(ataque)));
    }
}
