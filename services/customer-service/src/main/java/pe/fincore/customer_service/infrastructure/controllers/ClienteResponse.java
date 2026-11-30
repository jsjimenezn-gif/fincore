package pe.fincore.customer_service.infrastructure.controllers;

import pe.fincore.customer_service.domain.model.Cliente;

public record ClienteResponse(String id, String tipoDocumento, String numeroDocumento, String nombres,
                              String apellidos, String correo, String telefono, String estado) {

    static ClienteResponse de(Cliente cliente) {
        return new ClienteResponse(cliente.id().toString(), cliente.documento().tipo().name(),
                cliente.documento().numero(), cliente.nombres(), cliente.apellidos(),
                cliente.correo().valor(), cliente.telefono().valor(), cliente.estado().name());
    }
}
