package pe.fincore.transaction_service.application.usecases;

import pe.fincore.transaction_service.domain.model.ClaveIdempotencia;
import pe.fincore.transaction_service.domain.model.Dinero;
import pe.fincore.transaction_service.domain.model.Transferencia;

import java.util.UUID;

public interface OperarDineroUseCase {

    ResultadoOperacion depositar(ComandoDeposito comando);

    ResultadoOperacion retirar(ComandoRetiro comando);

    ResultadoOperacion transferir(ComandoTransferencia comando);

    record ComandoDeposito(UUID usuarioId, ClaveIdempotencia clave, UUID cuentaId, Dinero monto) {
    }

    record ComandoRetiro(UUID usuarioId, ClaveIdempotencia clave, UUID cuentaId, Dinero monto) {
    }

    record ComandoTransferencia(UUID usuarioId, ClaveIdempotencia clave, UUID cuentaOrigenId,
                                UUID cuentaDestinoId, Dinero monto) {
    }

    /** «repetida» es true cuando la clave ya se había usado y se devuelve el resultado de la primera vez. */
    record ResultadoOperacion(Transferencia transferencia, boolean repetida) {
    }
}
