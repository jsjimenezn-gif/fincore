package pe.fincore.customer_service.application.exceptions;

public class ClienteYaExisteException extends RuntimeException {

    public ClienteYaExisteException() {
        super("Ya existe un cliente con ese documento");
    }
}
