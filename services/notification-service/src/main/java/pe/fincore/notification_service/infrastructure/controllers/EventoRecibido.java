package pe.fincore.notification_service.infrastructure.controllers;

import pe.fincore.notification_service.domain.model.OperacionNotificable;

import java.math.BigDecimal;
import java.util.UUID;

/** El aviso tal como lo envía transaction-service. */
public record EventoRecibido(UUID eventoId, String tipoEvento, String ocurridoEn, UUID usuarioId,
                             UUID transferenciaId, String tipoOperacion, UUID cuentaOrigenId, UUID cuentaDestinoId,
                             UUID clienteOrigenId, UUID clienteDestinoId, BigDecimal monto, String moneda,
                             String estado, String motivo) {

    OperacionNotificable aOperacion() {
        return new OperacionNotificable(eventoId, tipoOperacion, estado, clienteOrigenId, clienteDestinoId,
                monto, moneda, motivo);
    }
}
