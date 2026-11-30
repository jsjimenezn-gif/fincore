package pe.fincore.customer_service.infrastructure.controllers;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import pe.fincore.customer_service.domain.model.TipoDocumento;

public record RegistrarClienteRequest(
        @NotNull TipoDocumento tipoDocumento,
        @NotBlank @Size(max = 20) String numeroDocumento,
        @NotBlank @Size(max = 80) String nombres,
        @NotBlank @Size(max = 80) String apellidos,
        @NotBlank @Size(max = 120) String correo,
        @NotBlank @Size(max = 20) String telefono) {
}
