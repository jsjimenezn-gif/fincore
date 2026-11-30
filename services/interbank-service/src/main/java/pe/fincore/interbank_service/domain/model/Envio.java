package pe.fincore.interbank_service.domain.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record Envio(UUID referencia, String cciDestino, BigDecimal monto, String moneda, EstadoDeEnvio estado,
                    String motivo, Instant recibidoEn, Instant resueltoEn) {

    public Envio {
        if (referencia == null || cciDestino == null || cciDestino.isBlank() || monto == null || moneda == null
                || moneda.isBlank() || estado == null || recibidoEn == null) {
            throw new IllegalArgumentException("La referencia, el CCI, el monto y la moneda son obligatorios");
        }
        if (monto.signum() <= 0) {
            throw new IllegalArgumentException("El monto debe ser mayor que cero");
        }
    }
}
