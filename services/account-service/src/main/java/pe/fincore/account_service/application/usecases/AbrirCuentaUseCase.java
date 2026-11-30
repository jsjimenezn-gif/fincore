package pe.fincore.account_service.application.usecases;

import pe.fincore.account_service.domain.model.Cuenta;
import pe.fincore.account_service.domain.model.Moneda;
import pe.fincore.account_service.domain.model.TipoCuenta;

import java.util.UUID;

public interface AbrirCuentaUseCase {

    Cuenta abrir(ComandoApertura comando);

    record ComandoApertura(UUID clienteId, TipoCuenta tipo, Moneda moneda) {
    }
}
