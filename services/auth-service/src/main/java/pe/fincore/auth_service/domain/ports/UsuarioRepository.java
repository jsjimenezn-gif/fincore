package pe.fincore.auth_service.domain.ports;

import pe.fincore.auth_service.domain.model.Usuario;

import java.util.Optional;

public interface UsuarioRepository {

    Optional<Usuario> buscarPorUsername(String username);

    void guardar(Usuario usuario);
}
