package pe.fincore.transaction_service.domain.model;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Los dos precios del dólar, en soles. «compra»: lo que el BANCO paga cuando el cliente vende dólares.
 * «venta»: lo que el BANCO cobra cuando el cliente compra dólares. La venta nunca es menor que la compra.
 */
public record TipoDeCambio(BigDecimal compra, BigDecimal venta) {

    public TipoDeCambio {
        if (compra == null || venta == null) {
            throw new IllegalArgumentException("La compra y la venta son obligatorias");
        }
        if (compra.signum() <= 0 || venta.signum() <= 0) {
            throw new IllegalArgumentException("Los precios deben ser mayores que cero");
        }
        if (compra.stripTrailingZeros().scale() > 4 || venta.stripTrailingZeros().scale() > 4) {
            throw new IllegalArgumentException("Los precios admiten como máximo 4 decimales");
        }
        if (venta.compareTo(compra) < 0) {
            throw new IllegalArgumentException("El precio de venta no puede ser menor que el de compra");
        }
        compra = compra.setScale(4, RoundingMode.UNNECESSARY);
        venta = venta.setScale(4, RoundingMode.UNNECESSARY);
    }
}
