package pe.fincore.transaction_service.domain.model;

import java.util.UUID;

/** Una línea del libro contable: qué cuenta se movió, en qué sentido y por cuánto. Nunca se modifica. */
public record AsientoContable(UUID cuentaId, TipoAsiento tipo, Dinero monto) {

    public AsientoContable {
        if (cuentaId == null || tipo == null || monto == null) {
            throw new IllegalArgumentException("La cuenta, el tipo y el monto son obligatorios");
        }
        if (!monto.esMayorQueCero()) {
            throw new IllegalArgumentException("El monto de un asiento debe ser mayor que cero");
        }
    }
}
