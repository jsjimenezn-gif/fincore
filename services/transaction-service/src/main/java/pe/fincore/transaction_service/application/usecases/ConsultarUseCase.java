package pe.fincore.transaction_service.application.usecases;

import pe.fincore.transaction_service.domain.model.Dinero;
import pe.fincore.transaction_service.domain.model.Moneda;
import pe.fincore.transaction_service.domain.model.Movimiento;
import pe.fincore.transaction_service.domain.model.Transferencia;

import java.util.List;
import java.util.UUID;

public interface ConsultarUseCase {

    SaldoDeCuenta saldo(UUID cuentaId);

    List<Movimiento> movimientos(UUID cuentaId, Long antesDeId, int limite);

    Transferencia transferencia(UUID id);

    record SaldoDeCuenta(UUID cuentaId, Moneda moneda, Dinero contable, Dinero reservado, Dinero disponible) {
    }
}
