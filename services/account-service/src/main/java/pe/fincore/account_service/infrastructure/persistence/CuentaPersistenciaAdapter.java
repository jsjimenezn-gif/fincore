package pe.fincore.account_service.infrastructure.persistence;

import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Component;
import pe.fincore.account_service.domain.model.Cuenta;
import pe.fincore.account_service.domain.model.NumeroCuenta;
import pe.fincore.account_service.domain.ports.ConflictoDeConcurrenciaException;
import pe.fincore.account_service.domain.ports.CuentaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Component
public class CuentaPersistenciaAdapter implements CuentaRepository {

    private final CuentaJpaRepository jpa;

    public CuentaPersistenciaAdapter(CuentaJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public Optional<Cuenta> buscarPorId(UUID id) {
        return jpa.findById(id).map(CuentaMapper::aDominio);
    }

    @Override
    public Optional<Cuenta> buscarPorNumero(NumeroCuenta numero) {
        return jpa.findByNumeroCuenta(numero.valor()).map(CuentaMapper::aDominio);
    }

    @Override
    public List<Cuenta> buscarPorCliente(UUID clienteId) {
        return jpa.findByCustomerIdOrderByNumeroCuenta(clienteId).stream().map(CuentaMapper::aDominio).toList();
    }

    @Override
    public void guardar(Cuenta cuenta) {
        try {
            CuentaJpaEntity guardada = jpa.save(CuentaMapper.aEntidad(cuenta));
            cuenta.asignarVersion(guardada.getVersion());
        } catch (OptimisticLockingFailureException e) {
            throw new ConflictoDeConcurrenciaException(e);
        }
    }
}
