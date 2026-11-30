package pe.fincore.account_service.domain.model;

public class CuentaCerradaException extends RuntimeException {

    public CuentaCerradaException() {
        super("La cuenta está cerrada y no admite cambios");
    }
}
