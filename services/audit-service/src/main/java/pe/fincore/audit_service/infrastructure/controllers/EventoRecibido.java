package pe.fincore.audit_service.infrastructure.controllers;

import pe.fincore.audit_service.domain.model.RegistroDeAuditoria;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.UUID;

/** El aviso tal como lo envía transaction-service. */
public record EventoRecibido(UUID eventoId, String tipoEvento, String ocurridoEn, UUID usuarioId,
                             UUID transferenciaId, String tipoOperacion, UUID cuentaOrigenId, UUID cuentaDestinoId,
                             UUID clienteOrigenId, UUID clienteDestinoId, BigDecimal monto, String moneda,
                             String estado, String motivo) {

    RegistroDeAuditoria aRegistro() {
        Instant momento;
        try {
            momento = ocurridoEn == null ? null : Instant.parse(ocurridoEn);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("La fecha del evento no tiene un formato válido");
        }
        return new RegistroDeAuditoria(eventoId, tipoEvento, usuarioId, transferenciaId, tipoOperacion,
                cuentaOrigenId, cuentaDestinoId, monto, moneda, estado, motivo, momento);
    }
}
