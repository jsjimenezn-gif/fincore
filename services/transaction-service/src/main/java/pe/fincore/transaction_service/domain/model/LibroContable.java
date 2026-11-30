package pe.fincore.transaction_service.domain.model;

import java.util.List;

/**
 * La regla central: todo movimiento de dinero sale de una cuenta y entra en otra por el MISMO monto,
 * y deja dos asientos (un débito y un crédito) que siempre cuadran.
 * Sirve para transferencias, depósitos (caja -> cliente) y retiros (cliente -> caja).
 */
public final class LibroContable {

    private LibroContable() {
    }

    public static List<AsientoContable> mover(CuentaLedger origen, CuentaLedger destino, Dinero monto) {
        if (origen.cuentaId().equals(destino.cuentaId())) {
            throw new IllegalArgumentException("La cuenta de origen y la de destino deben ser distintas");
        }
        if (monto == null || !monto.esMayorQueCero()) {
            throw new IllegalArgumentException("El monto debe ser mayor que cero");
        }
        if (origen.moneda() != monto.moneda() || destino.moneda() != monto.moneda()) {
            throw new IllegalArgumentException("Las cuentas y el monto deben estar en la misma moneda");
        }
        // Primero se comprueba que AMBOS lados puedan, y recién después se modifica cualquiera:
        // así nunca queda una cuenta modificada y la otra no.
        origen.verificarPuedeDebitar(monto);
        destino.verificarPuedeAcreditar(monto);
        origen.debitar(monto);
        destino.acreditar(monto);
        return List.of(
                new AsientoContable(origen.cuentaId(), TipoAsiento.DEBITO, monto),
                new AsientoContable(destino.cuentaId(), TipoAsiento.CREDITO, monto));
    }
}
