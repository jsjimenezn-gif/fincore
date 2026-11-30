package pe.fincore.customer_service.domain.model;

import java.util.Locale;
import java.util.regex.Pattern;

public record Correo(String valor) {

    // Cada parte del dominio (etiqueta) NO puede contener puntos: así la expresión no tiene caminos ambiguos
    // y se evalúa en tiempo lineal (no hay «retroceso» que un texto malicioso pueda explotar).
    private static final Pattern FORMATO = Pattern.compile("^[^@\\s]+@[^@\\s.]+(?:\\.[^@\\s.]+)+$");

    public Correo {
        if (valor == null || valor.isBlank()) {
            throw new IllegalArgumentException("El correo es obligatorio");
        }
        valor = valor.trim().toLowerCase(Locale.ROOT);
        if (valor.length() > 120 || !FORMATO.matcher(valor).matches()) {
            throw new IllegalArgumentException("El correo no tiene un formato válido");
        }
    }
}
