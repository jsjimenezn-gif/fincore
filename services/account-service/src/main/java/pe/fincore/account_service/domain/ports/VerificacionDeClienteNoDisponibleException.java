package pe.fincore.account_service.domain.ports;

public class VerificacionDeClienteNoDisponibleException extends RuntimeException {

    public VerificacionDeClienteNoDisponibleException(Throwable causa) {
        super("No se pudo verificar al cliente en este momento", causa);
    }
}
