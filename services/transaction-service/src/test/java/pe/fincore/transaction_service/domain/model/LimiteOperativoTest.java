package pe.fincore.transaction_service.domain.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class LimiteOperativoTest {

    private static Dinero soles(String monto) {
        return Dinero.de(monto, Moneda.PEN);
    }

    private final LimiteOperativo limite = new LimiteOperativo(Moneda.PEN, TipoCuenta.AHORRO,
            soles("5000.00"), soles("20000.00"));

    @Test
    void aceptaUnMontoDentroDeAmbosLimites() {
        assertDoesNotThrow(() -> limite.verificar(soles("1000.00"), soles("0.00")));
    }

    @Test
    void elMontoJustoEnElLimiteEsValido() {
        assertDoesNotThrow(() -> limite.verificar(soles("5000.00"), soles("15000.00")));
    }

    @Test
    void rechazaUnMontoQueSuperaElLimitePorOperacion() {
        LimiteExcedidoException error = assertThrows(LimiteExcedidoException.class,
                () -> limite.verificar(soles("5000.01"), soles("0.00")));

        org.junit.jupiter.api.Assertions.assertTrue(error.getMessage().contains("por operación"));
    }

    @Test
    void rechazaUnMontoQueHaceSuperarElLimiteDiario() {
        LimiteExcedidoException error = assertThrows(LimiteExcedidoException.class,
                () -> limite.verificar(soles("5000.00"), soles("15000.01")));

        org.junit.jupiter.api.Assertions.assertTrue(error.getMessage().contains("diario"));
    }

    @Test
    void rechazaMontosEnOtraMoneda() {
        assertThrows(IllegalArgumentException.class,
                () -> limite.verificar(Dinero.de("10", Moneda.USD), Dinero.cero(Moneda.USD)));
    }

    @Test
    void elLimiteDiarioNoPuedeSerMenorQueElLimitePorOperacion() {
        assertThrows(IllegalArgumentException.class, () -> new LimiteOperativo(Moneda.PEN, TipoCuenta.AHORRO,
                soles("5000.00"), soles("4999.99")));
    }
}
