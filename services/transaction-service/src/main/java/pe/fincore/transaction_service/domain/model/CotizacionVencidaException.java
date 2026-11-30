package pe.fincore.transaction_service.domain.model;

public class CotizacionVencidaException extends RuntimeException {

    public CotizacionVencidaException() {
        super("La cotización venció: pida una nueva");
    }
}
