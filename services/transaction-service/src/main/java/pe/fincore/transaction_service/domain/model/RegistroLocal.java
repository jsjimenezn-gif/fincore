package pe.fincore.transaction_service.domain.model;

import java.util.UUID;

/** Lo que NOSOTROS tenemos anotado de una transferencia a otro banco. */
public record RegistroLocal(UUID referencia, EstadoTransferencia estado, Dinero monto) {
}
