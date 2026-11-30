package pe.fincore.transaction_service.domain.ports;

import pe.fincore.transaction_service.domain.model.EventoDeOperacion;

public interface RegistroDeEventos {

    /** Deja el aviso en la bandeja de salida. Debe llamarse DENTRO de la misma transacción que el movimiento. */
    void registrar(EventoDeOperacion evento);
}
