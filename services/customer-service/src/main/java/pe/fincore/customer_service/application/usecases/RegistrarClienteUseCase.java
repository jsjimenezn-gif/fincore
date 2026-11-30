package pe.fincore.customer_service.application.usecases;

import pe.fincore.customer_service.domain.model.Cliente;
import pe.fincore.customer_service.domain.model.TipoDocumento;

public interface RegistrarClienteUseCase {

    Cliente registrar(ComandoRegistro comando);

    record ComandoRegistro(TipoDocumento tipoDocumento, String numeroDocumento, String nombres,
                           String apellidos, String correo, String telefono) {
    }
}
