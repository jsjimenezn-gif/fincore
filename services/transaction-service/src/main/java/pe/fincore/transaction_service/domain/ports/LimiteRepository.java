package pe.fincore.transaction_service.domain.ports;

import pe.fincore.transaction_service.domain.model.LimiteOperativo;
import pe.fincore.transaction_service.domain.model.Moneda;
import pe.fincore.transaction_service.domain.model.TipoCuenta;

import java.util.Optional;

public interface LimiteRepository {

    Optional<LimiteOperativo> buscar(Moneda moneda, TipoCuenta tipoCuenta);
}
