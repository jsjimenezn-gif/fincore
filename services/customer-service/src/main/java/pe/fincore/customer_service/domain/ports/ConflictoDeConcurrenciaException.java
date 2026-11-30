package pe.fincore.customer_service.domain.ports;

/** Alguien más modificó al cliente entre que se leyó y se intentó guardar. */
public class ConflictoDeConcurrenciaException extends RuntimeException {

    public ConflictoDeConcurrenciaException(Throwable causa) {
        super("El cliente fue modificado por otra operación", causa);
    }
}
