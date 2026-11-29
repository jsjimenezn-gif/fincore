package pe.fincore.customer_service.domain.model;

import java.util.regex.Pattern;

/** Celular peruano: 9 dígitos que empiezan con 9. Acepta espacios, guiones y el prefijo +51. */
public record Telefono(String valor) {

    private static final Pattern CELULAR = Pattern.compile("9\\d{8}");

    public Telefono {
        if (valor == null || valor.isBlank()) {
            throw new IllegalArgumentException("El teléfono es obligatorio");
        }
        String limpio = valor.replaceAll("[\\s-]", "");
        if (limpio.startsWith("+51")) {
            limpio = limpio.substring(3);
        }
        if (!CELULAR.matcher(limpio).matches()) {
            throw new IllegalArgumentException("El teléfono debe ser un celular de 9 dígitos que empiece con 9");
        }
        valor = limpio;
    }
}
