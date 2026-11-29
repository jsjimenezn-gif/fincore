package pe.fincore.auth_service.infrastructure.persistence;

import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Component;
import pe.fincore.auth_service.domain.model.Usuario;
import pe.fincore.auth_service.domain.ports.ConflictoDeConcurrenciaException;
import pe.fincore.auth_service.domain.ports.UsuarioRepository;

import java.util.Optional;

@Component
public class UsuarioPersistenciaAdapter implements UsuarioRepository {

    private final UsuarioJpaRepository jpa;

    public UsuarioPersistenciaAdapter(UsuarioJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public Optional<Usuario> buscarPorUsername(String username) {
        return jpa.findByUsername(username).map(UsuarioMapper::aDominio);
    }

    @Override
    public void guardar(Usuario usuario) {
        try {
            UsuarioJpaEntity guardada = jpa.save(UsuarioMapper.aEntidad(usuario));
            usuario.asignarVersion(guardada.getVersion());
        } catch (OptimisticLockingFailureException e) {
            throw new ConflictoDeConcurrenciaException(e);
        }
    }
}
