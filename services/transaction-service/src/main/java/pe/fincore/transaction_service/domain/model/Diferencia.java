package pe.fincore.transaction_service.domain.model;

import java.util.UUID;

public record Diferencia(UUID referencia, String tipo, String estadoLocal, String estadoRemoto) {
}
