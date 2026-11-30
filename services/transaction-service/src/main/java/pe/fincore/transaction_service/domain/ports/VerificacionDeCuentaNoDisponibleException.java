package pe.fincore.transaction_service.domain.ports;

public class VerificacionDeCuentaNoDisponibleException extends RuntimeException {

    public VerificacionDeCuentaNoDisponibleException(Throwable causa) {
        super("No se pudo verificar la cuenta en este momento", causa);
    }
}
