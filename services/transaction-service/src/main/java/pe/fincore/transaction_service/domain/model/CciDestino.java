package pe.fincore.transaction_service.domain.model;

import java.util.regex.Pattern;

/** El Código de Cuenta Interbancario (CCI) de la cuenta destino: 20 dígitos; los 3 primeros identifican al banco. */
public record CciDestino(String valor) {

    private static final Pattern FORMATO = Pattern.compile("\\d{20}");
    private static final String NUESTRO_BANCO = "999";

    public CciDestino {
        if (valor == null) {
            throw new IllegalArgumentException("El CCI de destino es obligatorio");
        }
        valor = valor.trim();
        if (!FORMATO.matcher(valor).matches()) {
            throw new IllegalArgumentException("El CCI debe tener exactamente 20 dígitos");
        }
    }

    public String codigoDeBanco() {
        return valor.substring(0, 3);
    }

    public boolean esDeOtroBanco() {
        return !NUESTRO_BANCO.equals(codigoDeBanco());
    }
}
