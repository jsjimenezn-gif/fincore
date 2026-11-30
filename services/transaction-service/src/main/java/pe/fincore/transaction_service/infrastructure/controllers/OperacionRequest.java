package pe.fincore.transaction_service.infrastructure.controllers;

import jakarta.validation.constraints.NotNull;
import pe.fincore.transaction_service.domain.model.Moneda;

import java.math.BigDecimal;
import java.util.UUID;

/** Depósito o retiro sobre una cuenta. */
public record OperacionRequest(@NotNull UUID cuentaId, @NotNull BigDecimal monto, @NotNull Moneda moneda) {
}
