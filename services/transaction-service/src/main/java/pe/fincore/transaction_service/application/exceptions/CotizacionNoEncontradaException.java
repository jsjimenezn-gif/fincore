package pe.fincore.transaction_service.application.exceptions;

public class CotizacionNoEncontradaException extends RuntimeException {

    public CotizacionNoEncontradaException() {
        super("Cotización no encontrada");
    }
}
