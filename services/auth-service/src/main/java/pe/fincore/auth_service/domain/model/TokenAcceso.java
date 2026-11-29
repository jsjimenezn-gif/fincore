package pe.fincore.auth_service.domain.model;

import java.time.Instant;

public record TokenAcceso(String valor, Instant expiraEn) {
}
