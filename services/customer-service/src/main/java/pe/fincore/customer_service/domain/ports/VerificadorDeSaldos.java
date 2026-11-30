package pe.fincore.customer_service.domain.ports;

import java.util.UUID;

/**
 * Pregunta si algún producto del cliente tiene saldo (regla RF-07). Si no puede responder,
 * debe lanzar una excepción: ante la duda, el cliente NO se desactiva.
 */
public interface VerificadorDeSaldos {

    boolean tieneSaldo(UUID clienteId);
}
