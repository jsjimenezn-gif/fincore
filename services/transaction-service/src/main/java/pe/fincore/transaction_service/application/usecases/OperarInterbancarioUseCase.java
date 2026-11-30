package pe.fincore.transaction_service.application.usecases;

import pe.fincore.transaction_service.application.usecases.OperarDineroUseCase.ResultadoOperacion;
import pe.fincore.transaction_service.domain.model.CciDestino;
import pe.fincore.transaction_service.domain.model.ClaveIdempotencia;
import pe.fincore.transaction_service.domain.model.Dinero;

import java.util.UUID;

public interface OperarInterbancarioUseCase {

    /** Reserva el dinero y deja la operación EN_PROCESO; el resto lo completa la saga en segundo plano. */
    ResultadoOperacion solicitar(ComandoInterbancario comando);

    record ComandoInterbancario(UUID usuarioId, ClaveIdempotencia clave, UUID cuentaOrigenId, CciDestino cciDestino,
                                Dinero monto) {
    }
}
