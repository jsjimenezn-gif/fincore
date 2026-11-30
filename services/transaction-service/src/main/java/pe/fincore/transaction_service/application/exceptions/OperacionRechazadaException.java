package pe.fincore.transaction_service.application.exceptions;

/** La operación no puede hacerse (cuenta bloqueada, moneda distinta...). No llegó a mover ni a registrar nada. */
public class OperacionRechazadaException extends RuntimeException {

    public OperacionRechazadaException(String motivo) {
        super(motivo);
    }
}
