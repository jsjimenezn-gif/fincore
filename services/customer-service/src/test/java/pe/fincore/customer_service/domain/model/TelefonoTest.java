package pe.fincore.customer_service.domain.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TelefonoTest {

    @Test
    void aceptaUnCelularDeNueveDigitosQueEmpiezaConNueve() {
        assertEquals("987654321", new Telefono("987654321").valor());
    }

    @Test
    void quitaEspaciosGuionesYElPrefijoMasCincuentaYUno() {
        assertEquals("987654321", new Telefono("+51 987-654-321").valor());
    }

    @Test
    void rechazaNumerosQueNoEmpiezanConNueve() {
        assertThrows(IllegalArgumentException.class, () -> new Telefono("887654321"));
    }

    @Test
    void rechazaLongitudesIncorrectasYLetras() {
        assertThrows(IllegalArgumentException.class, () -> new Telefono("98765432"));
        assertThrows(IllegalArgumentException.class, () -> new Telefono("9876543210"));
        assertThrows(IllegalArgumentException.class, () -> new Telefono("98765432A"));
    }

    @Test
    void rechazaVacioONulo() {
        assertThrows(IllegalArgumentException.class, () -> new Telefono(" "));
        assertThrows(IllegalArgumentException.class, () -> new Telefono(null));
    }
}
