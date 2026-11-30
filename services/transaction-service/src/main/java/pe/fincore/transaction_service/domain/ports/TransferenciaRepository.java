package pe.fincore.transaction_service.domain.ports;

import pe.fincore.transaction_service.domain.model.AsientoContable;
import pe.fincore.transaction_service.domain.model.Movimiento;
import pe.fincore.transaction_service.domain.model.Transferencia;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TransferenciaRepository {

    Optional<Transferencia> buscarPorId(UUID id);

    /** Inserta si es nueva y actualiza si ya existía. */
    void guardar(Transferencia transferencia);

    void registrarAsientos(UUID transferenciaId, List<AsientoContable> asientos);

    /** Historial de una cuenta, del más reciente al más antiguo, empezando después de «antesDeId». */
    List<Movimiento> movimientos(UUID cuentaId, Long antesDeId, int limite);
}
