package pe.fincore.transaction_service.infrastructure.controllers;

import pe.fincore.transaction_service.application.usecases.ConsultarUseCase.SaldoDeCuenta;

import java.math.BigDecimal;

public record SaldoResponse(String cuentaId, String moneda, BigDecimal saldoContable, BigDecimal saldoReservado,
                            BigDecimal saldoDisponible) {

    static SaldoResponse de(SaldoDeCuenta saldo) {
        return new SaldoResponse(saldo.cuentaId().toString(), saldo.moneda().name(), saldo.contable().monto(),
                saldo.reservado().monto(), saldo.disponible().monto());
    }
}
