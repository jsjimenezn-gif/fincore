package pe.fincore.transaction_service.domain.ports;

import pe.fincore.transaction_service.domain.model.CciDestino;
import pe.fincore.transaction_service.domain.model.Dinero;

import java.util.UUID;

/** «referencia» identifica el envío: si se manda dos veces la misma, la cámara lo reconoce y no lo duplica. */
public record EnvioACamara(UUID referencia, CciDestino cciDestino, Dinero monto) {
}
