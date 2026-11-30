package pe.fincore.notification_service.infrastructure.controllers;

public class ClaveInternaInvalidaException extends RuntimeException {

    public ClaveInternaInvalidaException() {
        super("Clave interna inválida");
    }
}
