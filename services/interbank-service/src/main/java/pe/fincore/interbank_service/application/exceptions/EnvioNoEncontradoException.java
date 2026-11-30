package pe.fincore.interbank_service.application.exceptions;

public class EnvioNoEncontradoException extends RuntimeException {

    public EnvioNoEncontradoException() {
        super("Envío no encontrado");
    }
}
