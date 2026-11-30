package pe.fincore.customer_service.application.exceptions;

public class ClienteConSaldoException extends RuntimeException {

    public ClienteConSaldoException() {
        super("No se puede desactivar un cliente que tiene saldo");
    }
}
