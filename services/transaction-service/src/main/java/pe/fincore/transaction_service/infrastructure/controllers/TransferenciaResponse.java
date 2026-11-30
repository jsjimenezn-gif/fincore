package pe.fincore.transaction_service.infrastructure.controllers;

import pe.fincore.transaction_service.domain.model.Transferencia;

import java.math.BigDecimal;

public record TransferenciaResponse(String id, String tipo, String estado, String cuentaOrigenId,
                                    String cuentaDestinoId, BigDecimal monto, String moneda, String motivo) {

    static TransferenciaResponse de(Transferencia t) {
        return new TransferenciaResponse(t.id().toString(), t.tipo().name(), t.estado().name(),
                t.cuentaOrigenId().toString(), t.cuentaDestinoId().toString(), t.monto().monto(),
                t.monto().moneda().name(), t.motivo());
    }
}
