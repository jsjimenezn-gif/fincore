package pe.fincore.customer_service.infrastructure.persistence;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Component;
import pe.fincore.customer_service.application.exceptions.ClienteYaExisteException;
import pe.fincore.customer_service.domain.model.Cliente;
import pe.fincore.customer_service.domain.model.Documento;
import pe.fincore.customer_service.domain.ports.ClienteRepository;
import pe.fincore.customer_service.domain.ports.ConflictoDeConcurrenciaException;

import java.util.Optional;
import java.util.UUID;

@Component
public class ClientePersistenciaAdapter implements ClienteRepository {

    private final ClienteJpaRepository jpa;

    public ClientePersistenciaAdapter(ClienteJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public Optional<Cliente> buscarPorId(UUID id) {
        return jpa.findById(id).map(ClienteMapper::aDominio);
    }

    @Override
    public Optional<Cliente> buscarPorDocumento(Documento documento) {
        return jpa.findByTipoDocumentoAndNumeroDocumento(documento.tipo(), documento.numero())
                .map(ClienteMapper::aDominio);
    }

    @Override
    public void guardar(Cliente cliente) {
        boolean esNuevo = cliente.version() == null;
        try {
            ClienteJpaEntity guardada = jpa.save(ClienteMapper.aEntidad(cliente));
            cliente.asignarVersion(guardada.getVersion());
        } catch (OptimisticLockingFailureException e) {
            throw new ConflictoDeConcurrenciaException(e);
        } catch (DataIntegrityViolationException e) {
            // Última defensa: la restricción única de la base de datos detectó un documento repetido.
            if (esNuevo) {
                throw new ClienteYaExisteException();
            }
            throw e;
        }
    }
}
