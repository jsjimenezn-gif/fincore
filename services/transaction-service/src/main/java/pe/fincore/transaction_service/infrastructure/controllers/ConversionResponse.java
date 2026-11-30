package pe.fincore.transaction_service.infrastructure.controllers;

import pe.fincore.transaction_service.application.usecases.CambiarMonedaUseCase.ResultadoConversion;

public record ConversionResponse(TransferenciaResponse operacion, CotizacionResponse cotizacion) {

    static ConversionResponse de(ResultadoConversion resultado) {
        return new ConversionResponse(TransferenciaResponse.de(resultado.transferencia()),
                CotizacionResponse.de(resultado.cotizacion()));
    }
}
