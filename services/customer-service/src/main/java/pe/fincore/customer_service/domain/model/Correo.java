package pe.fincore.customer_service.domain.model;

import java.util.Locale;

public record Correo(String valor) {

    private static final int MAX_LARGO = 120;

    public Correo {
        if (valor == null || valor.isBlank()) {
            throw new IllegalArgumentException("El correo es obligatorio");
        }
        valor = valor.trim().toLowerCase(Locale.ROOT);
        if (valor.length() > MAX_LARGO || !tieneFormatoValido(valor)) {
            throw new IllegalArgumentException("El correo no tiene un formato válido");
        }
    }

    /**
     * Forma válida: «algo@dominio.sufijo», con un solo «@», sin espacios y con un dominio de al menos dos partes
     * separadas por puntos, ninguna vacía. Se valida a mano (sin expresión regular): se recorre el texto una sola vez,
     * así que no hay forma de que un texto malicioso lo vuelva lento ni de que agote la memoria.
     */
    private static boolean tieneFormatoValido(String correo) {
        int arroba = correo.indexOf('@');
        if (arroba < 1 || arroba != correo.lastIndexOf('@')) {
            return false;
        }
        if (correo.chars().anyMatch(Character::isWhitespace)) {
            return false;
        }
        String[] partesDelDominio = correo.substring(arroba + 1).split("\\.", -1);
        if (partesDelDominio.length < 2) {
            return false;
        }
        for (String parte : partesDelDominio) {
            if (parte.isEmpty()) {
                return false;
            }
        }
        return true;
    }
}
