package pe.fincore.account_service.infrastructure.controllers;

import pe.fincore.account_service.domain.model.Cuenta;

public record CuentaResponse(String id, String clienteId, String tipo, String moneda, String numeroCuenta,
                             String cci, String estado, String motivoBloqueo) {

    static CuentaResponse de(Cuenta cuenta) {
        return new CuentaResponse(cuenta.id().toString(), cuenta.clienteId().toString(), cuenta.tipo().name(),
                cuenta.moneda().name(), cuenta.numero().valor(), cuenta.cci().valor(), cuenta.estado().name(),
                cuenta.motivoBloqueo());
    }
}
