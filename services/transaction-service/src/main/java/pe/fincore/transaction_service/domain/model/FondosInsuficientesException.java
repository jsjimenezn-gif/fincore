package pe.fincore.transaction_service.domain.model;

public class FondosInsuficientesException extends RuntimeException {

    public FondosInsuficientesException() {
        super("Fondos insuficientes");
    }
}
