package pe.fincore.transaction_service.domain.model;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Un monto con su moneda. Reglas: nunca negativo, máximo 2 decimales (si llegan más se RECHAZA,
 * no se redondea en silencio) y no se pueden mezclar monedas distintas.
 */
public record Dinero(BigDecimal monto, Moneda moneda) implements Comparable<Dinero> {

    public Dinero {
        if (monto == null || moneda == null) {
            throw new IllegalArgumentException("El monto y la moneda son obligatorios");
        }
        if (monto.signum() < 0) {
            throw new IllegalArgumentException("El monto no puede ser negativo");
        }
        if (monto.stripTrailingZeros().scale() > 2) {
            throw new IllegalArgumentException("El monto admite como máximo 2 decimales");
        }
        monto = monto.setScale(2, RoundingMode.UNNECESSARY);
    }

    public static Dinero de(String monto, Moneda moneda) {
        return new Dinero(new BigDecimal(monto), moneda);
    }

    public static Dinero cero(Moneda moneda) {
        return new Dinero(BigDecimal.ZERO, moneda);
    }

    public Dinero sumar(Dinero otro) {
        exigirMismaMoneda(otro);
        return new Dinero(monto.add(otro.monto), moneda);
    }

    public Dinero restar(Dinero otro) {
        exigirMismaMoneda(otro);
        if (monto.compareTo(otro.monto) < 0) {
            throw new IllegalArgumentException("No se puede restar más de lo que hay");
        }
        return new Dinero(monto.subtract(otro.monto), moneda);
    }

    public boolean esCero() {
        return monto.signum() == 0;
    }

    public boolean esMayorQueCero() {
        return monto.signum() > 0;
    }

    public boolean esMayorQue(Dinero otro) {
        return compareTo(otro) > 0;
    }

    public boolean esMenorQue(Dinero otro) {
        return compareTo(otro) < 0;
    }

    @Override
    public int compareTo(Dinero otro) {
        exigirMismaMoneda(otro);
        return monto.compareTo(otro.monto);
    }

    private void exigirMismaMoneda(Dinero otro) {
        if (moneda != otro.moneda) {
            throw new IllegalArgumentException("No se pueden combinar montos de monedas distintas");
        }
    }
}
