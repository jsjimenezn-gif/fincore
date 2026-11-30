package pe.fincore.transaction_service.infrastructure.controllers;

import jakarta.validation.constraints.NotNull;
import pe.fincore.transaction_service.domain.model.Moneda;

import java.math.BigDecimal;
import java.util.UUID;

public record TransferenciaRequest(@NotNull UUID cuentaOrigenId, @NotNull UUID cuentaDestinoId,
                                   @NotNull BigDecimal monto, @NotNull Moneda moneda) {
}
