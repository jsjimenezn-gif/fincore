package pe.fincore.transaction_service.domain.model;

import java.time.LocalDate;
import java.util.List;

public record ReporteDeConciliacion(LocalDate fecha, int totalLocales, int totalRemotos, int coinciden,
                                    List<Diferencia> diferencias) {
}
