package pe.fincore.auth_service.application.exceptions;

import java.time.Instant;

public class CuentaBloqueadaException extends RuntimeException {

    private final Instant bloqueadoHasta;

    public CuentaBloqueadaException(Instant bloqueadoHasta) {
        super("La cuenta está bloqueada temporalmente");
        this.bloqueadoHasta = bloqueadoHasta;
    }

    public Instant bloqueadoHasta() {
        return bloqueadoHasta;
    }
}
