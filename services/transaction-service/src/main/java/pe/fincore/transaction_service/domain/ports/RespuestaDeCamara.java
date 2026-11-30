package pe.fincore.transaction_service.domain.ports;

/** estado: PENDIENTE, ACEPTADA o RECHAZADA. */
public record RespuestaDeCamara(String estado, String motivo) {
}
