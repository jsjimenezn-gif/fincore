package pe.fincore.account_service.domain.ports;

import pe.fincore.account_service.domain.model.NumeroCuenta;

public interface GeneradorNumeroCuenta {

    /** Entrega el siguiente número de cuenta, que nunca se repite. */
    NumeroCuenta siguiente();
}
