package pe.fincore.account_service.domain.ports;

import pe.fincore.account_service.domain.model.Cuenta;
import pe.fincore.account_service.domain.model.NumeroCuenta;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CuentaRepository {

    Optional<Cuenta> buscarPorId(UUID id);

    Optional<Cuenta> buscarPorNumero(NumeroCuenta numero);

    List<Cuenta> buscarPorCliente(UUID clienteId);

    void guardar(Cuenta cuenta);
}
