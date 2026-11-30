package pe.fincore.transaction_service.domain.model;

import java.util.regex.Pattern;

/**
 * Identificador único que la aplicación genera para CADA intento de operación. Si el mismo llega dos
 * veces (por un reintento o un doble clic), el dinero se mueve una sola vez.
 */
public record ClaveIdempotencia(String valor) {

    private static final Pattern FORMATO = Pattern.compile("[A-Za-z0-9_-]{8,64}");

    public ClaveIdempotencia {
        if (valor == null) {
            throw new IllegalArgumentException("La clave de idempotencia es obligatoria");
        }
        valor = valor.trim();
        if (!FORMATO.matcher(valor).matches()) {
            throw new IllegalArgumentException(
                    "La clave de idempotencia debe tener de 8 a 64 caracteres: letras, números, guion o guion bajo");
        }
    }
}
