package pe.fincore.transaction_service.domain.model;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Compara nuestro registro con el de la cámara. NO corrige nada: solo informa las diferencias. */
public final class Conciliador {

    private Conciliador() {
    }

    public static ReporteDeConciliacion comparar(LocalDate fecha, List<RegistroLocal> locales, List<RegistroRemoto> remotos) {
        Map<UUID, RegistroRemoto> remotosPorReferencia = new HashMap<>();
        remotos.forEach(r -> remotosPorReferencia.put(r.referencia(), r));
        List<Diferencia> diferencias = new ArrayList<>();
        int coinciden = 0;

        for (RegistroLocal local : locales) {
            RegistroRemoto remoto = remotosPorReferencia.remove(local.referencia());
            if (remoto == null) {
                diferencias.add(new Diferencia(local.referencia(), "NO_EXISTE_EN_CAMARA", local.estado().name(), null));
            } else if (!local.monto().equals(remoto.monto())) {
                diferencias.add(new Diferencia(local.referencia(), "MONTO_DISTINTO", local.estado().name(), remoto.estado()));
            } else {
                String tipo = tipoDeDiferencia(local.estado(), remoto.estado());
                if (tipo == null) {
                    coinciden++;
                } else {
                    diferencias.add(new Diferencia(local.referencia(), tipo, local.estado().name(), remoto.estado()));
                }
            }
        }
        for (RegistroRemoto sobrante : remotosPorReferencia.values()) {
            diferencias.add(new Diferencia(sobrante.referencia(), "NO_EXISTE_LOCALMENTE", null, sobrante.estado()));
        }
        return new ReporteDeConciliacion(fecha, locales.size(), remotos.size(), coinciden, diferencias);
    }

    /** Devuelve null si ambos lados coinciden. */
    private static String tipoDeDiferencia(EstadoTransferencia local, String remoto) {
        return switch (local) {
            case COMPLETADA -> switch (remoto) {
                case "ACEPTADA" -> null;
                case "RECHAZADA" -> "COMPLETADA_LOCAL_RECHAZADA_REMOTA";
                default -> "COMPLETADA_LOCAL_PENDIENTE_REMOTA";
            };
            case REVERSADA -> switch (remoto) {
                case "RECHAZADA" -> null;
                case "ACEPTADA" -> "REVERSADA_LOCAL_ACEPTADA_REMOTA";
                default -> "REVERSADA_LOCAL_PENDIENTE_REMOTA";
            };
            case EN_PROCESO -> switch (remoto) {
                case "PENDIENTE" -> null;
                default -> "RESULTADO_NO_APLICADO";
            };
            default -> "ESTADO_LOCAL_INESPERADO";
        };
    }
}
