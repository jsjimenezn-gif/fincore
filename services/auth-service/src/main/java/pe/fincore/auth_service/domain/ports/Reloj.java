package pe.fincore.auth_service.domain.ports;

import java.time.Instant;

@FunctionalInterface
public interface Reloj {

    Instant ahora();
}
