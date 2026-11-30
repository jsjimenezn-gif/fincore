package pe.fincore.customer_service.infrastructure.clients;

import org.springframework.stereotype.Component;
import pe.fincore.customer_service.domain.ports.VerificadorDeSaldos;

import java.util.UUID;

/**
 * PROVISIONAL: todavía no existe transaction-service, así que no hay saldos que consultar.
 * Cuando exista, esta clase se reemplaza por una que le pregunte por HTTP (con tiempo
 * máximo de espera) y que falle de forma segura si no obtiene respuesta.
 */
@Component
public class VerificadorDeSaldosProvisional implements VerificadorDeSaldos {

    @Override
    public boolean tieneSaldo(UUID clienteId) {
        return false;
    }
}
