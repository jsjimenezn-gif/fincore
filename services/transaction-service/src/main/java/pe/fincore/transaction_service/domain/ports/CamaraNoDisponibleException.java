package pe.fincore.transaction_service.domain.ports;

public class CamaraNoDisponibleException extends RuntimeException {

    public CamaraNoDisponibleException(Throwable causa) {
        super("La cámara interbancaria no respondió correctamente", causa);
    }
}
