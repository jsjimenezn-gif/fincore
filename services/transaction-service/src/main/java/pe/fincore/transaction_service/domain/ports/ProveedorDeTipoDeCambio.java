package pe.fincore.transaction_service.domain.ports;

import pe.fincore.transaction_service.domain.model.TipoDeCambio;

public interface ProveedorDeTipoDeCambio {

    TipoDeCambio actual();
}
