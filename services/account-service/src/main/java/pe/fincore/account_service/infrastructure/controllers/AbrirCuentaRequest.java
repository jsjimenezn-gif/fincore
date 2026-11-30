package pe.fincore.account_service.infrastructure.controllers;

import jakarta.validation.constraints.NotNull;
import pe.fincore.account_service.domain.model.Moneda;
import pe.fincore.account_service.domain.model.TipoCuenta;

import java.util.UUID;

public record AbrirCuentaRequest(@NotNull UUID clienteId, @NotNull TipoCuenta tipo, @NotNull Moneda moneda) {
}
