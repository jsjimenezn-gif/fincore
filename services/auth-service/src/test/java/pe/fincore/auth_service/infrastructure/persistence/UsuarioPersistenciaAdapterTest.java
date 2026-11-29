package pe.fincore.auth_service.infrastructure.persistence;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import pe.fincore.auth_service.TestcontainersConfiguration;
import pe.fincore.auth_service.domain.model.EstadoUsuario;
import pe.fincore.auth_service.domain.model.Rol;
import pe.fincore.auth_service.domain.model.Usuario;
import pe.fincore.auth_service.domain.ports.ConflictoDeConcurrenciaException;
import pe.fincore.auth_service.domain.ports.UsuarioRepository;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
class UsuarioPersistenciaAdapterTest {

    private static final Instant AHORA = Instant.parse("2026-11-28T10:00:00Z");

    @Autowired
    private UsuarioRepository repositorio;

    private String usernameUnico() {
        return "u-" + UUID.randomUUID().toString().substring(0, 8);
    }

    private Usuario nuevoUsuario(String username) {
        return Usuario.crear(username, "hash-de-prueba", Set.of(Rol.CLIENTE, Rol.AUDITOR), null);
    }

    @Test
    void guardaYRecuperaUnUsuarioConSusRoles() {
        String username = usernameUnico();
        UUID customerId = UUID.randomUUID();
        Usuario nuevo = Usuario.crear(username, "hash-de-prueba", Set.of(Rol.CLIENTE, Rol.AUDITOR), customerId);

        repositorio.guardar(nuevo);
        Usuario leido = repositorio.buscarPorUsername(username).orElseThrow();

        assertEquals(nuevo.id(), leido.id());
        assertEquals("hash-de-prueba", leido.passwordHash());
        assertEquals(Set.of(Rol.CLIENTE, Rol.AUDITOR), leido.roles());
        assertEquals(customerId, leido.customerId());
        assertEquals(EstadoUsuario.ACTIVO, leido.estado());
        assertEquals(0, leido.intentosFallidos());
    }

    @Test
    void buscarUnUsernameInexistenteDevuelveVacio() {
        assertTrue(repositorio.buscarPorUsername("no-existe-" + usernameUnico()).isEmpty());
    }

    @Test
    void elUsernameEsUnicoEnLaBaseDeDatos() {
        String username = usernameUnico();
        repositorio.guardar(nuevoUsuario(username));

        assertThrows(DataIntegrityViolationException.class,
                () -> repositorio.guardar(nuevoUsuario(username)));
    }

    @Test
    void conservaIntentosFallidosYBloqueoAlRecargar() {
        String username = usernameUnico();
        Usuario usuario = nuevoUsuario(username);
        repositorio.guardar(usuario);

        for (int i = 0; i < 5; i++) {
            usuario.registrarIntentoFallido(AHORA);
            repositorio.guardar(usuario);
        }
        Usuario leido = repositorio.buscarPorUsername(username).orElseThrow();

        assertTrue(leido.estaBloqueado(AHORA));
        assertEquals(usuario.bloqueadoHasta(), leido.bloqueadoHasta());
    }

    @Test
    void cadaActualizacionIncrementaLaVersion() {
        Usuario usuario = nuevoUsuario(usernameUnico());

        repositorio.guardar(usuario);
        assertNotNull(usuario.version());
        long primera = usuario.version();

        usuario.registrarIntentoFallido(AHORA);
        repositorio.guardar(usuario);

        assertEquals(primera + 1, usuario.version());
    }

    @Test
    void dosActualizacionesConLaMismaVersionProvocanConflicto() {
        String username = usernameUnico();
        repositorio.guardar(nuevoUsuario(username));
        Usuario copiaA = repositorio.buscarPorUsername(username).orElseThrow();
        Usuario copiaB = repositorio.buscarPorUsername(username).orElseThrow();

        copiaA.registrarIntentoFallido(AHORA);
        repositorio.guardar(copiaA);
        copiaB.registrarIntentoFallido(AHORA);

        assertThrows(ConflictoDeConcurrenciaException.class, () -> repositorio.guardar(copiaB));
        assertEquals(1, repositorio.buscarPorUsername(username).orElseThrow().intentosFallidos());
    }
}
