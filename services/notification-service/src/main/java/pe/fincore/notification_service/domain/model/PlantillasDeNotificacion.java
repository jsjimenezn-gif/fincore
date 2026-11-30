package pe.fincore.notification_service.domain.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Las reglas de a quién se avisa y con qué mensaje. */
public final class PlantillasDeNotificacion {

    private static final int MAX_ASUNTO = 120;
    private static final int MAX_MENSAJE = 500;

    private PlantillasDeNotificacion() {
    }

    public static List<Notificacion> para(OperacionNotificable op) {
        List<Notificacion> lista = new ArrayList<>();
        String importe = importe(op.monto(), op.moneda());

        if ("COMPLETADA".equals(op.estado())) {
            switch (op.tipoOperacion()) {
                case "DEPOSITO" -> agregar(lista, op, op.clienteDestinoId(), "DEPOSITO_RECIBIDO",
                        "Depósito recibido", "Se acreditaron " + importe + " en tu cuenta.");
                case "RETIRO" -> agregar(lista, op, op.clienteOrigenId(), "RETIRO_REALIZADO",
                        "Retiro realizado", "Se retiraron " + importe + " de tu cuenta.");
                case "TRANSFERENCIA" -> {
                    agregar(lista, op, op.clienteOrigenId(), "TRANSFERENCIA_ENVIADA",
                            "Transferencia enviada", "Enviaste " + importe + " desde tu cuenta.");
                    agregar(lista, op, op.clienteDestinoId(), "TRANSFERENCIA_RECIBIDA",
                            "Transferencia recibida", "Recibiste " + importe + " en tu cuenta.");
                }
                case "INTERBANCARIA" -> agregar(lista, op, op.clienteOrigenId(), "TRANSFERENCIA_INTERBANCARIA_ENVIADA",
                        "Transferencia a otro banco enviada", "Se enviaron " + importe + " a otra entidad desde tu cuenta.");
                case "CONVERSION" -> agregar(lista, op, op.clienteOrigenId(), "CONVERSION_REALIZADA",
                        "Conversión realizada", "Realizaste una conversión de moneda por " + importe + " desde tu cuenta.");
                default -> {
                    // Tipo de operación que aún no genera avisos.
                }
            }
        } else if ("REVERSADA".equals(op.estado())) {
            String motivo = op.motivo() == null ? "no especificado" : op.motivo();
            agregar(lista, op, op.clienteOrigenId(), "OPERACION_REVERSADA", "Operación revertida",
                    "Tu operación de " + importe + " no se concretó y el dinero sigue disponible en tu cuenta. Motivo: " + motivo);
        } else if ("RECHAZADA".equals(op.estado())) {
            // Se avisa a quien pidió la operación: el origen si es cliente; en un depósito, el cliente destino.
            UUID destinatario = op.clienteOrigenId() != null ? op.clienteOrigenId() : op.clienteDestinoId();
            String motivo = op.motivo() == null ? "no especificado" : op.motivo();
            agregar(lista, op, destinatario, "OPERACION_RECHAZADA", "Operación rechazada",
                    "No se pudo realizar tu operación de " + importe + ". Motivo: " + motivo);
        }
        return lista;
    }

    private static void agregar(List<Notificacion> lista, OperacionNotificable op, UUID cliente, String plantilla,
                                String asunto, String mensaje) {
        if (cliente == null) {
            return;
        }
        lista.add(new Notificacion(op.eventoId(), cliente, plantilla, recortar(asunto, MAX_ASUNTO),
                recortar(mensaje, MAX_MENSAJE)));
    }

    private static String importe(BigDecimal monto, String moneda) {
        String simbolo = "PEN".equals(moneda) ? "S/" : "USD".equals(moneda) ? "US$" : moneda;
        return simbolo + " " + monto.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private static String recortar(String texto, int maximo) {
        return texto.length() <= maximo ? texto : texto.substring(0, maximo);
    }
}
