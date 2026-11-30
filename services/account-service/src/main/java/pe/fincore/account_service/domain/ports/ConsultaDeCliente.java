package pe.fincore.account_service.domain.ports;

import java.util.UUID;

/**
 * Pregunta a customer-service en qué estado está un cliente. Si NO se puede saber (el servicio no
 * responde, rechaza nuestro pase, etc.) debe lanzar VerificacionDeClienteNoDisponibleException:
 * ante la duda, no se abre la cuenta.
 */
public interface ConsultaDeCliente {

    EstadoDelCliente consultar(UUID clienteId);
}
