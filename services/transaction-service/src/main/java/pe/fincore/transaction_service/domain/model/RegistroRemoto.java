package pe.fincore.transaction_service.domain.model;

import java.util.UUID;

/** Lo que LA CÁMARA tiene anotado de la misma transferencia. */
public record RegistroRemoto(UUID referencia, String estado, Dinero monto) {
}
