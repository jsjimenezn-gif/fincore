package pe.fincore.transaction_service.infrastructure.controllers;

import pe.fincore.transaction_service.domain.model.Movimiento;

import java.math.BigDecimal;

public record MovimientoResponse(long id, String transferenciaId, String tipo, BigDecimal monto, String moneda,
                                 String fecha) {

    static MovimientoResponse de(Movimiento m) {
        return new MovimientoResponse(m.id(), m.transferenciaId().toString(), m.tipo().name(), m.monto().monto(),
                m.monto().moneda().name(), m.fecha().toString());
    }
}
