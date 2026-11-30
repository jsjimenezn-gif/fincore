package pe.fincore.interbank_service.domain.model;

import java.util.Set;

/**
 * SIMULADO: las reglas de ejemplo con que la «cámara» decide qué hacer con una orden. En la vida real las decide
 * el banco destino; aquí sirven para probar los distintos caminos de la saga.
 *  - Banco desconocido o CCI mal formado: rechazada.
 *  - CCI que termina en 0000: rechazada (cuenta inexistente).
 *  - CCI que termina en 9999: nunca responde (para probar los plazos).
 *  - Cualquier otro: aceptada.
 */
public final class ReglasDeCamara {

    private static final Set<String> BANCOS = Set.of("002", "003", "009", "011");

    private ReglasDeCamara() {
    }

    public static Decision decidir(String cciDestino) {
        if (cciDestino == null || !cciDestino.matches("\\d{20}")) {
            return new Decision(EstadoDeEnvio.RECHAZADA, "CCI inválido");
        }
        if (!BANCOS.contains(cciDestino.substring(0, 3))) {
            return new Decision(EstadoDeEnvio.RECHAZADA, "La entidad destino no existe en la cámara");
        }
        if (cciDestino.endsWith("0000")) {
            return new Decision(EstadoDeEnvio.RECHAZADA, "Cuenta destino inexistente o cerrada");
        }
        if (cciDestino.endsWith("9999")) {
            return new Decision(EstadoDeEnvio.PENDIENTE, null);
        }
        return new Decision(EstadoDeEnvio.ACEPTADA, null);
    }
}
