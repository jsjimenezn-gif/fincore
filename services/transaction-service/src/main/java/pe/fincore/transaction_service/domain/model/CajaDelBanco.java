package pe.fincore.transaction_service.domain.model;

import java.util.UUID;

/** Las cajas propias del banco (una por moneda). Sus identificadores son fijos y se crean en la migración. */
public final class CajaDelBanco {

    public static final UUID CAJA_PEN = UUID.fromString("00000000-0000-0000-0000-00000000c001");
    public static final UUID CAJA_USD = UUID.fromString("00000000-0000-0000-0000-00000000c002");

    private CajaDelBanco() {
    }

    public static UUID de(Moneda moneda) {
        return switch (moneda) {
            case PEN -> CAJA_PEN;
            case USD -> CAJA_USD;
        };
    }

    public static boolean esCaja(UUID cuentaId) {
        return CAJA_PEN.equals(cuentaId) || CAJA_USD.equals(cuentaId);
    }
}
