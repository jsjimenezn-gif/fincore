package pe.fincore.interbank_service.domain.ports;

import pe.fincore.interbank_service.domain.model.EstadoDeEnvio;
import pe.fincore.interbank_service.domain.model.Envio;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EnvioRepository {

    /** Devuelve false si esa referencia ya existía (una orden repetida). */
    boolean insertarSiNoExiste(Envio envio);

    Optional<Envio> buscar(UUID referencia);

    /** Solo cambia un envío que siga PENDIENTE. */
    boolean resolver(UUID referencia, EstadoDeEnvio estado, String motivo, Instant ahora);

    List<Envio> delDia(LocalDate fecha);
}
