package pe.fincore.transaction_service.infrastructure.outbox;

import java.util.UUID;

public record EventoPendiente(UUID id, String payloadJson, int intentos) {
}
