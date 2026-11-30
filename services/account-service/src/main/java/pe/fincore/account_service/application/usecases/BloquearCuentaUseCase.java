package pe.fincore.account_service.application.usecases;

import pe.fincore.account_service.domain.model.Cuenta;

import java.util.UUID;

public interface BloquearCuentaUseCase {

    Cuenta bloquear(UUID id, String motivo);
}
