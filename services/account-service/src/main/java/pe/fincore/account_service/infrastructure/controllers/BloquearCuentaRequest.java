package pe.fincore.account_service.infrastructure.controllers;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record BloquearCuentaRequest(@NotBlank @Size(max = 200) String motivo) {
}
