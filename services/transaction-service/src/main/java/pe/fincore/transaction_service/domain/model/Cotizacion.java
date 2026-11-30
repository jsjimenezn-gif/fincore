package pe.fincore.transaction_service.domain.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Un precio fijado hasta «expiraEn». Si «transferenciaId» tiene valor, ya se usó. */
public record Cotizacion(UUID id, UUID usuarioId, Dinero origen, Dinero destino, BigDecimal tasa, Instant expiraEn,
                         UUID transferenciaId) {

    public Cotizacion {
        if (id == null || usuarioId == null || origen == null || destino == null || tasa == null || expiraEn == null) {
            throw new IllegalArgumentException("Todos los datos de la cotización son obligatorios");
        }
        if (origen.moneda() == destino.moneda()) {
            throw new IllegalArgumentException("La moneda de origen y la de destino deben ser distintas");
        }
        if (!origen.esMayorQueCero() || !destino.esMayorQueCero()) {
            throw new IllegalArgumentException("Los montos de la cotización deben ser mayores que cero");
        }
    }

    /** La cotización vence justo al llegar a su hora de expiración. */
    public boolean estaVencida(Instant ahora) {
        return !ahora.isBefore(expiraEn);
    }

    public boolean yaFueUsada() {
        return transferenciaId != null;
    }
}
