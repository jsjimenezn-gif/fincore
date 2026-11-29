package pe.fincore.auth_service.domain.ports;

import pe.fincore.auth_service.domain.model.TokenAcceso;
import pe.fincore.auth_service.domain.model.Usuario;

import java.time.Instant;

public interface EmisorToken {

    TokenAcceso emitir(Usuario usuario, Instant ahora);
}
