package pe.fincore.transaction_service.application.services;

import pe.fincore.transaction_service.domain.model.Dinero;
import pe.fincore.transaction_service.domain.model.TipoOperacion;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;

/** Un «resumen» de la solicitud: sirve para detectar que se reutilizó una clave con datos distintos. */
final class Huella {

    private Huella() {
    }

    static String de(TipoOperacion tipo, UUID origen, UUID destino, Dinero monto) {
        return resumir(tipo + "|" + origen + "|" + destino + "|" + monto.moneda() + "|" + monto.monto().toPlainString());
    }

    static String de(TipoOperacion tipo, UUID origen, UUID destino, UUID cotizacionId) {
        return resumir(tipo + "|" + origen + "|" + destino + "|cotizacion:" + cotizacionId);
    }

    static String de(TipoOperacion tipo, UUID origen, String destinoExterno, Dinero monto) {
        return resumir(tipo + "|" + origen + "|externo:" + destinoExterno + "|" + monto.moneda() + "|"
                + monto.monto().toPlainString());
    }

    private static String resumir(String base) {
        try {
            byte[] resumen = MessageDigest.getInstance("SHA-256").digest(base.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(resumen);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
