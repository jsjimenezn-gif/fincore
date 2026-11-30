package pe.fincore.interbank_service.domain.ports;

import java.time.Instant;

@FunctionalInterface
public interface Reloj {

    Instant ahora();
}
