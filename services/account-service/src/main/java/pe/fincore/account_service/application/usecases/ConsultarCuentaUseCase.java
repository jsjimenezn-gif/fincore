package pe.fincore.account_service.application.usecases;

import pe.fincore.account_service.domain.model.Cuenta;

import java.util.List;
import java.util.UUID;

public interface ConsultarCuentaUseCase {

    Cuenta porId(UUID id);

    Cuenta porNumero(String numero);

    List<Cuenta> delCliente(UUID clienteId);
}
