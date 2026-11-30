package pe.fincore.transaction_service.infrastructure.outbox;

import pe.fincore.transaction_service.domain.model.EventoDeOperacion;

import java.util.UUID;

/** Arma el JSON del aviso a mano: así no depende de la versión de ninguna librería de JSON. */
public final class EventoJson {

    private EventoJson() {
    }

    public static String de(EventoDeOperacion e) {
        return "{"
                + campo("eventoId", texto(e.eventoId())) + ","
                + campo("tipoEvento", texto(e.tipoEvento())) + ","
                + campo("ocurridoEn", texto(e.ocurridoEn().toString())) + ","
                + campo("usuarioId", texto(e.usuarioId())) + ","
                + campo("transferenciaId", texto(e.transferenciaId())) + ","
                + campo("tipoOperacion", texto(e.tipoOperacion().name())) + ","
                + campo("cuentaOrigenId", texto(e.cuentaOrigenId())) + ","
                + campo("cuentaDestinoId", texto(e.cuentaDestinoId())) + ","
                + campo("clienteOrigenId", texto(e.clienteOrigenId())) + ","
                + campo("clienteDestinoId", texto(e.clienteDestinoId())) + ","
                + campo("monto", e.monto().monto().toPlainString()) + ","
                + campo("moneda", texto(e.monto().moneda().name())) + ","
                + campo("estado", texto(e.estado().name())) + ","
                + campo("motivo", texto(e.motivo()))
                + "}";
    }

    private static String campo(String nombre, String valorJson) {
        return "\"" + nombre + "\":" + valorJson;
    }

    private static String texto(UUID valor) {
        return valor == null ? "null" : "\"" + valor + "\"";
    }

    static String texto(String valor) {
        if (valor == null) {
            return "null";
        }
        StringBuilder salida = new StringBuilder("\"");
        for (char c : valor.toCharArray()) {
            switch (c) {
                case '"' -> salida.append("\\\"");
                case '\\' -> salida.append("\\\\");
                case '\n' -> salida.append("\\n");
                case '\r' -> salida.append("\\r");
                case '\t' -> salida.append("\\t");
                default -> {
                    if (c < 0x20) {
                        salida.append(String.format("\\u%04x", (int) c));
                    } else {
                        salida.append(c);
                    }
                }
            }
        }
        return salida.append('"').toString();
    }
}
