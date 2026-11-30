package pe.fincore.customer_service.application.usecases;

import pe.fincore.customer_service.domain.model.Cliente;

import java.util.UUID;

public interface ActualizarContactoUseCase {

    Cliente actualizar(ComandoContacto comando);

    record ComandoContacto(UUID id, String correo, String telefono) {
    }
}
