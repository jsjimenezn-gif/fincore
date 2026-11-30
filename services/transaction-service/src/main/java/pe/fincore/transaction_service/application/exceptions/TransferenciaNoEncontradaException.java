package pe.fincore.transaction_service.application.exceptions;

public class TransferenciaNoEncontradaException extends RuntimeException {

    public TransferenciaNoEncontradaException() {
        super("Operación no encontrada");
    }
}
