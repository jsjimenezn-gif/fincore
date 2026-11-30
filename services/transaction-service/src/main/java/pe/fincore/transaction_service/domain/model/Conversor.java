package pe.fincore.transaction_service.domain.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/** Calcula cuánto se recibe al convertir. El redondeo es SIEMPRE hacia abajo: nunca se regalan centavos. */
public final class Conversor {

    private Conversor() {
    }

    public static Cotizacion cotizar(UUID usuarioId, Dinero origen, Moneda monedaDestino, TipoDeCambio tipo,
                                     Instant ahora, Duration vigencia) {
        if (usuarioId == null || origen == null || monedaDestino == null || tipo == null) {
            throw new IllegalArgumentException("El usuario, el monto, la moneda de destino y el precio son obligatorios");
        }
        if (origen.moneda() == monedaDestino) {
            throw new IllegalArgumentException("La moneda de origen y la de destino deben ser distintas");
        }
        if (!origen.esMayorQueCero()) {
            throw new IllegalArgumentException("El monto debe ser mayor que cero");
        }
        BigDecimal tasa;
        BigDecimal montoDestino;
        if (origen.moneda() == Moneda.USD) {
            // El cliente VENDE dólares: el banco los COMPRA, al precio de compra.
            tasa = tipo.compra();
            montoDestino = origen.monto().multiply(tasa).setScale(2, RoundingMode.DOWN);
        } else {
            // El cliente COMPRA dólares: el banco los VENDE, al precio de venta.
            tasa = tipo.venta();
            montoDestino = origen.monto().divide(tasa, 2, RoundingMode.DOWN);
        }
        Dinero destino = new Dinero(montoDestino, monedaDestino);
        if (!destino.esMayorQueCero()) {
            throw new IllegalArgumentException("El monto es demasiado pequeño para convertirse");
        }
        return new Cotizacion(UUID.randomUUID(), usuarioId, origen, destino, tasa, ahora.plus(vigencia), null);
    }
}
