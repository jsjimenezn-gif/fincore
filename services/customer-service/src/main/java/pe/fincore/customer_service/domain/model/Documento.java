package pe.fincore.customer_service.domain.model;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Documento de identidad. Reglas simplificadas (a validar contra las fuentes oficiales
 * de RENIEC, Migraciones y SUNAT antes de un uso real): DNI de 8 dígitos, RUC de 11 dígitos
 * y carné de extranjería alfanumérico de 9 a 12 caracteres.
 */
public record Documento(TipoDocumento tipo, String numero) {

    private static final Pattern DNI = Pattern.compile("\\d{8}");
    private static final Pattern RUC = Pattern.compile("\\d{11}");
    private static final Pattern CE = Pattern.compile("[A-Z0-9]{9,12}");

    public Documento {
        if (tipo == null) {
            throw new IllegalArgumentException("El tipo de documento es obligatorio");
        }
        if (numero == null || numero.isBlank()) {
            throw new IllegalArgumentException("El número de documento es obligatorio");
        }
        numero = numero.trim().toUpperCase(Locale.ROOT);
        Pattern patron = switch (tipo) {
            case DNI -> DNI;
            case RUC -> RUC;
            case CE -> CE;
        };
        if (!patron.matcher(numero).matches()) {
            throw new IllegalArgumentException("El número de documento no tiene un formato válido para " + tipo);
        }
    }
}
