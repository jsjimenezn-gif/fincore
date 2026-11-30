package pe.fincore.transaction_service.infrastructure.controllers;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import pe.fincore.transaction_service.domain.model.Moneda;

import java.math.BigDecimal;
import java.util.UUID;

public record InterbancariaRequest(@NotNull UUID cuentaOrigenId, @NotBlank String cciDestino, @NotNull BigDecimal monto,
                                   @NotNull Moneda moneda) {
}
