package pe.fincore.auth_service.domain.ports;

/**
 * Parte del contrato de UsuarioRepository: alguien más modificó el usuario
 * entre que se leyó y se intentó guardar.
 */
public class ConflictoDeConcurrenciaException extends RuntimeException {

    public ConflictoDeConcurrenciaException() {
        super("El usuario fue modificado por otra operación");
    }

    public ConflictoDeConcurrenciaException(Throwable causa) {
        super("El usuario fue modificado por otra operación", causa);
    }
}
