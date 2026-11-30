package pe.fincore.transaction_service.domain.ports;

import pe.fincore.transaction_service.domain.model.Moneda;
import pe.fincore.transaction_service.domain.model.TipoCuenta;

import java.util.UUID;

/** Lo que account-service nos dice de una cuenta. */
public record DatosDeCuenta(UUID id, UUID clienteId, Moneda moneda, TipoCuenta tipo, boolean activa) {
}
