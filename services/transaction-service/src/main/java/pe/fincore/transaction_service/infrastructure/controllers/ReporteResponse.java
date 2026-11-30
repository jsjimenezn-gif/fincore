package pe.fincore.transaction_service.infrastructure.controllers;

import pe.fincore.transaction_service.domain.model.ReporteDeConciliacion;

import java.util.List;

public record ReporteResponse(String fecha, int totalLocales, int totalRemotos, int coinciden,
                              List<DiferenciaResponse> diferencias) {

    public record DiferenciaResponse(String referencia, String tipo, String estadoLocal, String estadoRemoto) {
    }

    static ReporteResponse de(ReporteDeConciliacion r) {
        return new ReporteResponse(r.fecha().toString(), r.totalLocales(), r.totalRemotos(), r.coinciden(),
                r.diferencias().stream().map(d -> new DiferenciaResponse(d.referencia().toString(), d.tipo(),
                        d.estadoLocal(), d.estadoRemoto())).toList());
    }
}
