package pe.fincore.customer_service.infrastructure.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import pe.fincore.customer_service.domain.model.TipoDocumento;

import java.util.Optional;
import java.util.UUID;

public interface ClienteJpaRepository extends JpaRepository<ClienteJpaEntity, UUID> {

    Optional<ClienteJpaEntity> findByTipoDocumentoAndNumeroDocumento(TipoDocumento tipoDocumento, String numeroDocumento);
}
