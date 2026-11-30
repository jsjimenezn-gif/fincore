package pe.fincore.transaction_service.domain.ports;

import java.util.Optional;
import java.util.UUID;

/**
 * Le pregunta a account-service por una cuenta. Vacío = no existe. Si NO se puede saber (no responde,
 * rechaza el pase...) lanza VerificacionDeCuentaNoDisponibleException: ante la duda, no se mueve dinero.
 */
public interface CuentaGateway {

    Optional<DatosDeCuenta> consultar(UUID cuentaId);
}
