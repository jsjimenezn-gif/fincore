package pe.fincore.auth_service.infrastructure.controllers;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(
        @NotBlank @Size(max = 60) String username,
        // 72: BCrypt solo considera los primeros 72 bytes de la clave.
        @NotBlank @Size(max = 72) String password) {
}
