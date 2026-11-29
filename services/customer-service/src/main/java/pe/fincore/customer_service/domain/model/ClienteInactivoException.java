package pe.fincore.customer_service.domain.model;

public class ClienteInactivoException extends RuntimeException {

    public ClienteInactivoException() {
        super("No se puede modificar un cliente inactivo");
    }
}
