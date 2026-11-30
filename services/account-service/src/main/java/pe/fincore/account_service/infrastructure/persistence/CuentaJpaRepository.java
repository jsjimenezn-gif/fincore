package pe.fincore.account_service.infrastructure.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CuentaJpaRepository extends JpaRepository<CuentaJpaEntity, UUID> {

    Optional<CuentaJpaEntity> findByNumeroCuenta(String numeroCuenta);

    List<CuentaJpaEntity> findByCustomerIdOrderByNumeroCuenta(UUID customerId);
}
