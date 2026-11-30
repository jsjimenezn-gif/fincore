package pe.fincore.transaction_service.application.usecases;

import pe.fincore.transaction_service.domain.model.ReporteDeConciliacion;

import java.time.LocalDate;

public interface ConciliarUseCase {

    ReporteDeConciliacion conciliar(LocalDate fecha);
}
