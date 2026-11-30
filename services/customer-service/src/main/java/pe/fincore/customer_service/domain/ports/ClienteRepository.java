package pe.fincore.customer_service.domain.ports;

import pe.fincore.customer_service.domain.model.Cliente;
import pe.fincore.customer_service.domain.model.Documento;

import java.util.Optional;
import java.util.UUID;

public interface ClienteRepository {

    Optional<Cliente> buscarPorId(UUID id);

    Optional<Cliente> buscarPorDocumento(Documento documento);

    void guardar(Cliente cliente);
}
