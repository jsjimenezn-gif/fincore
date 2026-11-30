package pe.fincore.account_service.application.exceptions;

public class CuentaNoEncontradaException extends RuntimeException {

    public CuentaNoEncontradaException() {
        super("Cuenta no encontrada");
    }
}
