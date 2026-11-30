package pe.fincore.audit_service.infrastructure.controllers;

import pe.fincore.audit_service.domain.model.RegistroDeAuditoria;

import java.math.BigDecimal;

public record RegistroResponse(String eventoId, String tipoEvento, String actorId, String transferenciaId,
                               String tipoOperacion, String cuentaOrigenId, String cuentaDestinoId, BigDecimal monto,
                               String moneda, String resultado, String motivo, String ocurridoEn) {

    static RegistroResponse de(RegistroDeAuditoria r) {
        return new RegistroResponse(r.eventoId().toString(), r.tipoEvento(), r.actorId().toString(),
                texto(r.transferenciaId()), r.tipoOperacion(), texto(r.cuentaOrigenId()), texto(r.cuentaDestinoId()),
                r.monto(), r.moneda(), r.resultado(), r.motivo(), r.ocurridoEn().toString());
    }

    private static String texto(Object valor) {
        return valor == null ? null : valor.toString();
    }
}
