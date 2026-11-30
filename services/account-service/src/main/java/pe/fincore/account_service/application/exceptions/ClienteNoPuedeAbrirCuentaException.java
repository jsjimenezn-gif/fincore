package pe.fincore.account_service.application.exceptions;

public class ClienteNoPuedeAbrirCuentaException extends RuntimeException {

    public ClienteNoPuedeAbrirCuentaException(String motivo) {
        super(motivo);
    }
}
