package pe.fincore.transaction_service.domain.model;

import java.util.UUID;

/** Las cuentas puente de la mesa de cambio: por ahí «pasa» el dinero de cada moneda en una conversión. */
public final class CuentasPuente {

    public static final UUID PUENTE_PEN = UUID.fromString("00000000-0000-0000-0000-00000000c101");
    public static final UUID PUENTE_USD = UUID.fromString("00000000-0000-0000-0000-00000000c102");

    private CuentasPuente() {
    }

    public static UUID de(Moneda moneda) {
        return switch (moneda) {
            case PEN -> PUENTE_PEN;
            case USD -> PUENTE_USD;
        };
    }
}
