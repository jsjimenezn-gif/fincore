package pe.fincore.transaction_service.domain.model;

public class LiquidezInsuficienteException extends RuntimeException {

    public LiquidezInsuficienteException() {
        super("El banco no tiene liquidez suficiente para esta conversión");
    }
}
