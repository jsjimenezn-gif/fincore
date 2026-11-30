package pe.fincore.account_service.domain.ports;

/** Alguien más modificó la cuenta entre que se leyó y se intentó guardar. */
public class ConflictoDeConcurrenciaException extends RuntimeException {

    public ConflictoDeConcurrenciaException(Throwable causa) {
        super("La cuenta fue modificada por otra operación", causa);
    }
}
