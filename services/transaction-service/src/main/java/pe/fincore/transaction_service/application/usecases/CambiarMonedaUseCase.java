package pe.fincore.transaction_service.application.usecases;

import pe.fincore.transaction_service.domain.model.ClaveIdempotencia;
import pe.fincore.transaction_service.domain.model.Cotizacion;
import pe.fincore.transaction_service.domain.model.Dinero;
import pe.fincore.transaction_service.domain.model.Moneda;
import pe.fincore.transaction_service.domain.model.Transferencia;

import java.util.UUID;

public interface CambiarMonedaUseCase {

    Cotizacion cotizar(ComandoCotizacion comando);

    ResultadoConversion convertir(ComandoConversion comando);

    record ComandoCotizacion(UUID usuarioId, Dinero monto, Moneda monedaDestino) {
    }

    record ComandoConversion(UUID usuarioId, ClaveIdempotencia clave, UUID cuentaOrigenId, UUID cuentaDestinoId,
                             UUID cotizacionId) {
    }

    record ResultadoConversion(Transferencia transferencia, Cotizacion cotizacion, boolean repetida) {
    }
}
