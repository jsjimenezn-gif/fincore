package pe.fincore.transaction_service.domain.ports;

import pe.fincore.transaction_service.domain.model.Moneda;

import java.util.UUID;

public record CuentaPorBloquear(UUID cuentaId, Moneda moneda) {
}
