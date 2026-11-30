package pe.fincore.transaction_service.infrastructure.controllers;

import pe.fincore.transaction_service.domain.model.Cotizacion;

import java.math.BigDecimal;

public record CotizacionResponse(String id, String monedaOrigen, BigDecimal montoOrigen, String monedaDestino,
                                 BigDecimal montoDestino, BigDecimal tasa, String expiraEn) {

    static CotizacionResponse de(Cotizacion c) {
        return new CotizacionResponse(c.id().toString(), c.origen().moneda().name(), c.origen().monto(),
                c.destino().moneda().name(), c.destino().monto(), c.tasa(), c.expiraEn().toString());
    }
}
