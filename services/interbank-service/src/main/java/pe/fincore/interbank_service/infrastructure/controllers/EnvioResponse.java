package pe.fincore.interbank_service.infrastructure.controllers;

import pe.fincore.interbank_service.domain.model.Envio;

import java.math.BigDecimal;

public record EnvioResponse(String referencia, String cciDestino, BigDecimal monto, String moneda, String estado,
                            String motivo, String recibidoEn) {

    static EnvioResponse de(Envio e) {
        return new EnvioResponse(e.referencia().toString(), e.cciDestino(), e.monto(), e.moneda(), e.estado().name(),
                e.motivo(), e.recibidoEn().toString());
    }
}
