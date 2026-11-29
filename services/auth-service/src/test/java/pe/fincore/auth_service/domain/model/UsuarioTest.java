package pe.fincore.auth_service.domain.model;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UsuarioTest {

    private static final Instant AHORA = Instant.parse("2026-11-28T10:00:00Z");

    private Usuario nuevoUsuario() {
        return Usuario.crear("jperez", "hash-de-prueba", Set.of(Rol.CLIENTE), UUID.randomUUID());
    }

    private void fallar(Usuario usuario, int veces) {
        for (int i = 0; i < veces; i++) {
            usuario.registrarIntentoFallido(AHORA);
        }
    }

    @Test
    void usuarioNuevoEstaActivoYSinIntentosFallidos() {
        Usuario usuario = nuevoUsuario();

        assertEquals(EstadoUsuario.ACTIVO, usuario.estado());
        assertEquals(0, usuario.intentosFallidos());
        assertTrue(usuario.puedeIniciarSesion(AHORA));
    }

    @Test
    void elUsernameSeNormalizaAMinusculasYSinEspacios() {
        Usuario usuario = Usuario.crear("  JPerez ", "hash", Set.of(Rol.CLIENTE), null);

        assertEquals("jperez", usuario.username());
    }

    @Test
    void noSeCreaUsuarioSinRoles() {
        assertThrows(IllegalArgumentException.class,
                () -> Usuario.crear("jperez", "hash", Set.of(), null));
    }

    @Test
    void noSeCreaUsuarioSinUsernameNiHash() {
        assertThrows(IllegalArgumentException.class,
                () -> Usuario.crear(" ", "hash", Set.of(Rol.CLIENTE), null));
        assertThrows(IllegalArgumentException.class,
                () -> Usuario.crear("jperez", "", Set.of(Rol.CLIENTE), null));
    }

    @Test
    void cuatroIntentosFallidosNoBloquean() {
        Usuario usuario = nuevoUsuario();

        fallar(usuario, 4);

        assertEquals(4, usuario.intentosFallidos());
        assertFalse(usuario.estaBloqueado(AHORA));
    }

    @Test
    void elQuintoIntentoFallidoBloqueaPorQuinceMinutos() {
        Usuario usuario = nuevoUsuario();

        fallar(usuario, 5);

        assertTrue(usuario.estaBloqueado(AHORA));
        assertEquals(AHORA.plus(Duration.ofMinutes(15)), usuario.bloqueadoHasta());
        assertFalse(usuario.puedeIniciarSesion(AHORA));
        assertEquals(0, usuario.intentosFallidos());
    }

    @Test
    void elBloqueoDuraExactamenteQuinceMinutos() {
        Usuario usuario = nuevoUsuario();
        fallar(usuario, 5);

        Instant unSegundoAntes = AHORA.plus(Duration.ofMinutes(15)).minusSeconds(1);
        Instant alVencer = AHORA.plus(Duration.ofMinutes(15));

        assertTrue(usuario.estaBloqueado(unSegundoAntes));
        assertFalse(usuario.estaBloqueado(alVencer));
        assertTrue(usuario.puedeIniciarSesion(alVencer));
    }

    @Test
    void unLoginExitosoReiniciaElContador() {
        Usuario usuario = nuevoUsuario();
        fallar(usuario, 3);

        usuario.registrarLoginExitoso();

        assertEquals(0, usuario.intentosFallidos());
    }

    @Test
    void unUsuarioDesactivadoNoPuedeIniciarSesion() {
        Usuario usuario = nuevoUsuario();

        usuario.desactivar();

        assertFalse(usuario.puedeIniciarSesion(AHORA));
    }
}