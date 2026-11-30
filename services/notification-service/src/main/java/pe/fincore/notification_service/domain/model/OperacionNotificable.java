package pe.fincore.notification_service.domain.model;

import java.math.BigDecimal;
import java.util.UUID;

/** Lo que el servicio necesita saber de una operación para decidir a quién avisar. */
public record OperacionNotificable(UUID eventoId, String tipoOperacion, String estado, UUID clienteOrigenId,
                                   UUID clienteDestinoId, BigDecimal monto, String moneda, String motivo) {

    public OperacionNotificable {
        if (eventoId == null || tipoOperacion == null || estado == null || monto == null || moneda == null) {
            throw new IllegalArgumentException(
                    "El evento no tiene todos los datos obligatorios (eventoId, tipoOperacion, estado, monto y moneda)");
        }
    }
}
