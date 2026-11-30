package pe.fincore.transaction_service.domain.model;

public class CotizacionYaUsadaException extends RuntimeException {

    public CotizacionYaUsadaException() {
        super("La cotización ya fue utilizada");
    }
}
