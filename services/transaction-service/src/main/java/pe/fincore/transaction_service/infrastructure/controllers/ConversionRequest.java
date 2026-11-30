package pe.fincore.transaction_service.infrastructure.controllers;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record ConversionRequest(@NotNull UUID cuentaOrigenId, @NotNull UUID cuentaDestinoId, @NotNull UUID cotizacionId) {
}
