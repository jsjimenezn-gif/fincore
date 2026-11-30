package pe.fincore.account_service.infrastructure.persistence;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Component;
import pe.fincore.account_service.domain.model.NumeroCuenta;
import pe.fincore.account_service.domain.ports.GeneradorNumeroCuenta;

/**
 * Usa una SECUENCIA de PostgreSQL: la propia base de datos entrega cada número una sola vez,
 * aunque lleguen muchas solicitudes simultáneas. Puede haber «huecos» (un número que se pidió y
 * no llegó a usarse), y eso es normal y aceptable.
 */
@Component
public class GeneradorNumeroCuentaSql implements GeneradorNumeroCuenta {

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public NumeroCuenta siguiente() {
        Number siguiente = (Number) entityManager
                .createNativeQuery("select nextval('seq_numero_cuenta')")
                .getSingleResult();
        return NumeroCuenta.desdeSecuencia(siguiente.longValue());
    }
}
