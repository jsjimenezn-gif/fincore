package pe.fincore.transaction_service.domain.ports;

import pe.fincore.transaction_service.domain.model.Dinero;
import pe.fincore.transaction_service.domain.model.Moneda;

import java.time.LocalDate;
import java.util.UUID;

public interface AcumuladoDiarioRepository {

    /** Bloquea y devuelve cuánto ha movido la cuenta ese día. Solo dentro de una transacción. */
    Dinero bloquearYObtener(UUID cuentaId, LocalDate fecha, Moneda moneda);

    void sumar(UUID cuentaId, LocalDate fecha, Dinero monto);

    /** Devuelve al cupo del día lo que ya no se usó (por ejemplo, una operación revertida). */
    void restar(UUID cuentaId, LocalDate fecha, Dinero monto);
}
