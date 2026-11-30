package pe.fincore.auth_service.infrastructure.config;

import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import pe.fincore.auth_service.domain.model.Rol;
import pe.fincore.auth_service.domain.model.Usuario;
import pe.fincore.auth_service.domain.ports.PasswordHasher;
import pe.fincore.auth_service.domain.ports.UsuarioRepository;

import java.util.Set;

/** Solo se activa con el perfil «dev». Nunca debe existir en un ambiente real. */
@Configuration
@Profile("dev")
public class DatosDeDesarrollo {

    private static final String CLAVE_DE_DESARROLLO = "Clave-123";

    @Bean
    CommandLineRunner usuariosDeDesarrollo(UsuarioRepository usuarios, PasswordHasher hasher) {
        return argumentos -> {
            crearSiNoExiste(usuarios, hasher, "operador1", Rol.OPERADOR);
            crearSiNoExiste(usuarios, hasher, "cliente1", Rol.CLIENTE);
            crearSiNoExiste(usuarios, hasher, "auditor1", Rol.AUDITOR);
        };
    }

    private void crearSiNoExiste(UsuarioRepository usuarios, PasswordHasher hasher, String username, Rol rol) {
        if (usuarios.buscarPorUsername(username).isEmpty()) {
            usuarios.guardar(Usuario.crear(username, hasher.hashear(CLAVE_DE_DESARROLLO), Set.of(rol), null));
        }
    }
}
