package pe.fincore.customer_service.infrastructure.persistence;

import pe.fincore.customer_service.domain.model.Cliente;
import pe.fincore.customer_service.domain.model.Correo;
import pe.fincore.customer_service.domain.model.Documento;
import pe.fincore.customer_service.domain.model.Telefono;

final class ClienteMapper {

    private ClienteMapper() {
    }

    static ClienteJpaEntity aEntidad(Cliente cliente) {
        return new ClienteJpaEntity(cliente.id(), cliente.documento().tipo(), cliente.documento().numero(),
                cliente.nombres(), cliente.apellidos(), cliente.correo().valor(), cliente.telefono().valor(),
                cliente.estado(), cliente.version());
    }

    static Cliente aDominio(ClienteJpaEntity entidad) {
        return Cliente.reconstituir(entidad.getId(),
                new Documento(entidad.getTipoDocumento(), entidad.getNumeroDocumento()),
                entidad.getNombres(), entidad.getApellidos(),
                new Correo(entidad.getCorreo()), new Telefono(entidad.getTelefono()),
                entidad.getEstado(), entidad.getVersion());
    }
}
