package pe.fincore.transaction_service.domain.ports;

import java.util.UUID;

public record RegistroIdempotencia(String huella, UUID transferenciaId) {
}
