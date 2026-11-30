package pe.fincore.transaction_service.domain.ports;

import pe.fincore.transaction_service.domain.model.ClaveIdempotencia;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface IdempotenciaRepository {

    /** Busca una clave vigente (las vencidas se ignoran). */
    Optional<RegistroIdempotencia> buscar(UUID usuarioId, ClaveIdempotencia clave);

    /** Intenta reservar la clave. Devuelve false si otro intento ya la reservó. */
    boolean reservar(UUID usuarioId, ClaveIdempotencia clave, String huella, Instant expiraEn);

    void vincular(UUID usuarioId, ClaveIdempotencia clave, UUID transferenciaId);
}
