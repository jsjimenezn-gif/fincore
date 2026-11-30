package pe.fincore.audit_service.domain.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Una línea del registro de auditoría. */
public record RegistroDeAuditoria(UUID eventoId, String tipoEvento, UUID actorId, UUID transferenciaId,
                                  String tipoOperacion, UUID cuentaOrigenId, UUID cuentaDestinoId, BigDecimal monto,
                                  String moneda, String resultado, String motivo, Instant ocurridoEn) {

    public RegistroDeAuditoria {
        if (eventoId == null || tipoEvento == null || tipoEvento.isBlank() || actorId == null
                || resultado == null || resultado.isBlank() || ocurridoEn == null) {
            throw new IllegalArgumentException(
                    "El evento no tiene todos los datos obligatorios (eventoId, tipoEvento, usuarioId, estado y ocurridoEn)");
        }
    }
}
