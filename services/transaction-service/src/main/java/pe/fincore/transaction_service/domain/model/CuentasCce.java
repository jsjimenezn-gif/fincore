package pe.fincore.transaction_service.domain.model;

import java.util.UUID;

/** Cuentas de liquidación con la cámara interbancaria: ahí queda lo que enviamos a otros bancos. */
public final class CuentasCce {

    public static final UUID CCE_PEN = UUID.fromString("00000000-0000-0000-0000-00000000c201");
    public static final UUID CCE_USD = UUID.fromString("00000000-0000-0000-0000-00000000c202");

    private CuentasCce() {
    }

    public static UUID de(Moneda moneda) {
        return switch (moneda) {
            case PEN -> CCE_PEN;
            case USD -> CCE_USD;
        };
    }
}
