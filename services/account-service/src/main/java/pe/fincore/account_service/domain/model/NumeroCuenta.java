package pe.fincore.account_service.domain.model;

import java.util.regex.Pattern;

/** Número de cuenta propio de FinCore: exactamente 12 dígitos. */
public record NumeroCuenta(String valor) {

    private static final Pattern DOCE_DIGITOS = Pattern.compile("\\d{12}");
    private static final long MAXIMO = 999_999_999_999L;

    public NumeroCuenta {
        if (valor == null || !DOCE_DIGITOS.matcher(valor).matches()) {
            throw new IllegalArgumentException("El número de cuenta debe tener exactamente 12 dígitos");
        }
    }

    /** Convierte el siguiente número de una secuencia (1, 2, 3...) en un número de cuenta de 12 dígitos. */
    public static NumeroCuenta desdeSecuencia(long secuencia) {
        if (secuencia < 1 || secuencia > MAXIMO) {
            throw new IllegalArgumentException("La secuencia de cuentas está fuera del rango permitido");
        }
        return new NumeroCuenta(String.format("%012d", secuencia));
    }
}
