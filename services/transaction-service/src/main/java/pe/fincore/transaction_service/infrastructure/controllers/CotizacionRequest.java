package pe.fincore.transaction_service.infrastructure.controllers;

import jakarta.validation.constraints.NotNull;
import pe.fincore.transaction_service.domain.model.Moneda;

import java.math.BigDecimal;

public record CotizacionRequest(@NotNull Moneda monedaOrigen, @NotNull Moneda monedaDestino, @NotNull BigDecimal monto) {
}
