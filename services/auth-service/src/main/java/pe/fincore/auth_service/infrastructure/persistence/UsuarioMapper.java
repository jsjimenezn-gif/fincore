package pe.fincore.auth_service.infrastructure.persistence;

import pe.fincore.auth_service.domain.model.Rol;
import pe.fincore.auth_service.domain.model.Usuario;

import java.util.Set;
import java.util.stream.Collectors;

final class UsuarioMapper {

    private UsuarioMapper() {
    }

    static UsuarioJpaEntity aEntidad(Usuario usuario) {
        Set<Short> rolIds = usuario.roles().stream()
                .map(UsuarioMapper::idDe)
                .collect(Collectors.toSet());
        return new UsuarioJpaEntity(usuario.id(), usuario.username(), usuario.passwordHash(),
                usuario.estado(), usuario.intentosFallidos(), usuario.bloqueadoHasta(),
                usuario.customerId(), usuario.version(), rolIds);
    }

    static Usuario aDominio(UsuarioJpaEntity entidad) {
        Set<Rol> roles = entidad.getRolIds().stream()
                .map(UsuarioMapper::rolDe)
                .collect(Collectors.toSet());
        return Usuario.reconstituir(entidad.getId(), entidad.getUsername(), entidad.getPasswordHash(),
                roles, entidad.getCustomerId(), entidad.getEstado(), entidad.getIntentosFallidos(),
                entidad.getBloqueadoHasta(), entidad.getVersion());
    }

    // Debe coincidir con los datos que inserta la migración V1 en la tabla roles.
    static Short idDe(Rol rol) {
        return switch (rol) {
            case CLIENTE -> (short) 1;
            case OPERADOR -> (short) 2;
            case AUDITOR -> (short) 3;
        };
    }

    static Rol rolDe(Short id) {
        return switch (id) {
            case 1 -> Rol.CLIENTE;
            case 2 -> Rol.OPERADOR;
            case 3 -> Rol.AUDITOR;
            default -> throw new IllegalStateException("Rol desconocido en la base de datos: " + id);
        };
    }
}
