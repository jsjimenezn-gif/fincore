package pe.fincore.transaction_service.domain.model;

public class TransicionInvalidaException extends RuntimeException {

    public TransicionInvalidaException(EstadoTransferencia desde, EstadoTransferencia hacia) {
        super("Una transferencia " + desde + " no puede pasar a " + hacia);
    }
}
