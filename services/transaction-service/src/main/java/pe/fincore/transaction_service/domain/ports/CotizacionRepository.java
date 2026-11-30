package pe.fincore.transaction_service.domain.ports;

import pe.fincore.transaction_service.domain.model.Cotizacion;

import java.util.Optional;
import java.util.UUID;

public interface CotizacionRepository {

    void guardar(Cotizacion cotizacion);

    Optional<Cotizacion> buscar(UUID id);

    /** Bloquea la fila: dos conversiones con la misma cotización no pueden pasar a la vez. Solo dentro de una transacción. */
    Optional<Cotizacion> bloquear(UUID id);

    void marcarUsada(UUID cotizacionId, UUID transferenciaId);
}
