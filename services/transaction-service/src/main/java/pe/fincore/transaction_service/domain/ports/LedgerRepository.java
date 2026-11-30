package pe.fincore.transaction_service.domain.ports;

import pe.fincore.transaction_service.domain.model.CuentaLedger;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface LedgerRepository {

    /**
     * Bloquea las filas de las cuentas pedidas (creando las de clientes que aún no existan) y las
     * devuelve. Siempre las bloquea en el MISMO orden, para que dos operaciones cruzadas no se
     * queden esperando una a la otra. Solo se usa dentro de una transacción.
     */
    Map<UUID, CuentaLedger> bloquear(List<CuentaPorBloquear> cuentas);

    void guardar(CuentaLedger cuenta);

    /** Consulta sin bloquear. */
    Optional<CuentaLedger> buscar(UUID cuentaId);
}
