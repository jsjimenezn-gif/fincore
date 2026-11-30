package pe.fincore.customer_service.application.usecases;

import pe.fincore.customer_service.domain.model.Cliente;
import pe.fincore.customer_service.domain.model.TipoDocumento;

import java.util.UUID;

public interface ConsultarClienteUseCase {

    Cliente porId(UUID id);

    Cliente porDocumento(TipoDocumento tipo, String numero);
}
