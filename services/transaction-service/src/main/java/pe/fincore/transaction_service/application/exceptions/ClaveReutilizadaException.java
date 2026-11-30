package pe.fincore.transaction_service.application.exceptions;

public class ClaveReutilizadaException extends RuntimeException {

    public ClaveReutilizadaException() {
        super("La clave de idempotencia ya se usó con una solicitud distinta");
    }
}
