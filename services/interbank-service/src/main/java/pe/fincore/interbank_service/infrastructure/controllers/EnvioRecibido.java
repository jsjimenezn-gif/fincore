package pe.fincore.interbank_service.infrastructure.controllers;

import java.math.BigDecimal;
import java.util.UUID;

/** La orden tal como la envía transaction-service. */
public record EnvioRecibido(UUID referencia, String cciDestino, BigDecimal monto, String moneda) {
}
