package pe.fincore.customer_service.domain.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DocumentoTest {

    @Test
    void aceptaUnDniDeOchoDigitos() {
        assertEquals("45678912", new Documento(TipoDocumento.DNI, "45678912").numero());
    }

    @Test
    void rechazaUnDniConLetrasOConLongitudIncorrecta() {
        assertThrows(IllegalArgumentException.class, () -> new Documento(TipoDocumento.DNI, "4567891A"));
        assertThrows(IllegalArgumentException.class, () -> new Documento(TipoDocumento.DNI, "4567891"));
        assertThrows(IllegalArgumentException.class, () -> new Documento(TipoDocumento.DNI, "456789123"));
    }

    @Test
    void aceptaUnRucDeOnceDigitosYRechazaOtrasLongitudes() {
        assertEquals("20123456789", new Documento(TipoDocumento.RUC, "20123456789").numero());
        assertThrows(IllegalArgumentException.class, () -> new Documento(TipoDocumento.RUC, "2012345678"));
    }

    @Test
    void elCarneDeExtranjeriaSeNormalizaAMayusculas() {
        assertEquals("AB1234567", new Documento(TipoDocumento.CE, " ab1234567 ").numero());
    }

    @Test
    void rechazaUnCarneDeExtranjeriaMuyCorto() {
        assertThrows(IllegalArgumentException.class, () -> new Documento(TipoDocumento.CE, "AB123"));
    }

    @Test
    void ignoraLosEspaciosAlrededorDelNumero() {
        assertEquals("45678912", new Documento(TipoDocumento.DNI, "  45678912 ").numero());
    }

    @Test
    void exigeTipoYNumero() {
        assertThrows(IllegalArgumentException.class, () -> new Documento(null, "45678912"));
        assertThrows(IllegalArgumentException.class, () -> new Documento(TipoDocumento.DNI, " "));
        assertThrows(IllegalArgumentException.class, () -> new Documento(TipoDocumento.DNI, null));
    }

    @Test
    void dosDocumentosConElMismoContenidoSonIguales() {
        assertEquals(new Documento(TipoDocumento.DNI, "45678912"), new Documento(TipoDocumento.DNI, " 45678912"));
    }
}
