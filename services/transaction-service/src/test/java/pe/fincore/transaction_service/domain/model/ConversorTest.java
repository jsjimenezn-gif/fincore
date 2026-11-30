package pe.fincore.transaction_service.domain.model;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConversorTest {

    private static final TipoDeCambio PRECIOS = new TipoDeCambio(new BigDecimal("3.7350"), new BigDecimal("3.7650"));
    private static final UUID USUARIO = UUID.randomUUID();
    private static final Instant AHORA = Instant.parse("2026-11-30T10:00:00Z");

    private Cotizacion cotizar(Dinero monto, Moneda destino) {
        return Conversor.cotizar(USUARIO, monto, destino, PRECIOS, AHORA, Duration.ofSeconds(60));
    }

    @Test
    void cuandoElClienteVendeDolaresElBancoLosCompraAlPrecioDeCompra() {
        Cotizacion cotizacion = cotizar(Dinero.de("100", Moneda.USD), Moneda.PEN);

        assertEquals(Dinero.de("373.50", Moneda.PEN), cotizacion.destino());
        assertEquals(new BigDecimal("3.7350"), cotizacion.tasa());
    }

    @Test
    void cuandoElClienteCompraDolaresElBancoLosVendeAlPrecioDeVenta() {
        Cotizacion cotizacion = cotizar(Dinero.de("376.50", Moneda.PEN), Moneda.USD);

        assertEquals(Dinero.de("100.00", Moneda.USD), cotizacion.destino());
        assertEquals(new BigDecimal("3.7650"), cotizacion.tasa());
    }

    @Test
    void elRedondeoSiempreEsHaciaAbajoYNuncaRegalaCentavos() {
        // 100 / 3.7650 = 26.5604...
        assertEquals(Dinero.de("26.56", Moneda.USD), cotizar(Dinero.de("100", Moneda.PEN), Moneda.USD).destino());
        // 33.33 * 3.7350 = 124.48755
        assertEquals(Dinero.de("124.48", Moneda.PEN), cotizar(Dinero.de("33.33", Moneda.USD), Moneda.PEN).destino());
    }

    @Test
    void convertirYVolverAConvertirSiempreCuestaDinero() {
        Dinero cien = Dinero.de("100", Moneda.USD);
        Dinero enSoles = cotizar(cien, Moneda.PEN).destino();

        Dinero devuelta = cotizar(enSoles, Moneda.USD).destino();

        assertTrue(devuelta.esMenorQue(cien));
    }

    @Test
    void noSePuedeConvertirALaMismaMoneda() {
        assertThrows(IllegalArgumentException.class, () -> cotizar(Dinero.de("10", Moneda.PEN), Moneda.PEN));
    }

    @Test
    void noSePuedeConvertirUnMontoCero() {
        assertThrows(IllegalArgumentException.class, () -> cotizar(Dinero.cero(Moneda.PEN), Moneda.USD));
    }

    @Test
    void unMontoQueDariaCeroCentavosSeRechaza() {
        assertThrows(IllegalArgumentException.class, () -> cotizar(Dinero.de("0.01", Moneda.PEN), Moneda.USD));
    }

    @Test
    void losPreciosSeValidan() {
        assertThrows(IllegalArgumentException.class, () -> new TipoDeCambio(new BigDecimal("3.80"), new BigDecimal("3.70")));
        assertThrows(IllegalArgumentException.class, () -> new TipoDeCambio(new BigDecimal("0"), new BigDecimal("3.70")));
        assertThrows(IllegalArgumentException.class, () -> new TipoDeCambio(new BigDecimal("3.70001"), new BigDecimal("3.80")));
        assertThrows(IllegalArgumentException.class, () -> new TipoDeCambio(null, new BigDecimal("3.80")));
    }

    @Test
    void laCotizacionVenceAlCumplirseSuVigencia() {
        Cotizacion cotizacion = cotizar(Dinero.de("100", Moneda.USD), Moneda.PEN);

        assertFalse(cotizacion.estaVencida(AHORA.plusSeconds(59)));
        assertTrue(cotizacion.estaVencida(AHORA.plusSeconds(60)));
        assertTrue(cotizacion.estaVencida(AHORA.plusSeconds(61)));
        assertFalse(cotizacion.yaFueUsada());
    }
}
