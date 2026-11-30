package pe.fincore.customer_service.infrastructure.controllers;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ActualizarContactoRequest(
        @NotBlank @Size(max = 120) String correo,
        @NotBlank @Size(max = 20) String telefono) {
}
