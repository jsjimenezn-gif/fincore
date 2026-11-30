package pe.fincore.transaction_service.application.services;

import pe.fincore.transaction_service.application.usecases.ConciliarUseCase;
import pe.fincore.transaction_service.domain.model.Conciliador;
import pe.fincore.transaction_service.domain.model.ReporteDeConciliacion;
import pe.fincore.transaction_service.domain.ports.CamaraInterbancaria;
import pe.fincore.transaction_service.domain.ports.InterbancariaRepository;

import java.time.LocalDate;

public class ConciliacionDeInterbancarias implements ConciliarUseCase {

    private final InterbancariaRepository saga;
    private final CamaraInterbancaria camara;

    public ConciliacionDeInterbancarias(InterbancariaRepository saga, CamaraInterbancaria camara) {
        this.saga = saga;
        this.camara = camara;
    }

    @Override
    public ReporteDeConciliacion conciliar(LocalDate fecha) {
        if (fecha == null) {
            throw new IllegalArgumentException("La fecha es obligatoria");
        }
        return Conciliador.comparar(fecha, saga.delDia(fecha), camara.listarDelDia(fecha));
    }
}
