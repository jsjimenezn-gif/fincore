package pe.fincore.account_service.domain.model;

import java.math.BigInteger;
import java.util.regex.Pattern;

/**
 * Código de Cuenta Interbancario: 20 dígitos. Para las cuentas de FinCore se arma así:
 * entidad (3) + oficina (3) + número de cuenta (12) + dígitos de control (2).
 *
 * IMPORTANTE: el código de entidad (999) es ficticio y los dígitos de control usan una regla
 * simplificada, NO el algoritmo oficial. Para una conexión real con la CCE hay que validar el
 * formato contra la documentación vigente del BCRP y de la propia CCE.
 * Un CCI de otra entidad solo se valida por su formato (20 dígitos).
 */
public record Cci(String valor) {

    static final String ENTIDAD = "999";
    static final String OFICINA = "001";
    private static final Pattern VEINTE_DIGITOS = Pattern.compile("\\d{20}");

    public Cci {
        if (valor == null || !VEINTE_DIGITOS.matcher(valor).matches()) {
            throw new IllegalArgumentException("El CCI debe tener exactamente 20 dígitos");
        }
    }

    /** Genera el CCI de una cuenta de FinCore a partir de su número de cuenta. */
    public static Cci generarPara(NumeroCuenta numero) {
        String base = ENTIDAD + OFICINA + numero.valor();
        BigInteger resto = new BigInteger(base).multiply(BigInteger.valueOf(100)).mod(BigInteger.valueOf(97));
        int control = 98 - resto.intValue();
        return new Cci(base + String.format("%02d", control));
    }

    public boolean esDeNuestraEntidad() {
        return valor.startsWith(ENTIDAD);
    }

    /** Solo tiene sentido para CCI de nuestra entidad. */
    public String numeroDeCuenta() {
        return valor.substring(6, 18);
    }
}
