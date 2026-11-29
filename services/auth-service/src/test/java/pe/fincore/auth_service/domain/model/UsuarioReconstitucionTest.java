package pe.fincore.auth_service.domain.model;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class UsuarioReconstitucionTest {

    private static final Instant BLOQUEO = Instant.parse("2026-11-28T10:15:00Z");

    @Test
    void reconstituirConservaTodoElEstadoGuardado() {
        UUID id = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();

        Usuario usuario = Usuario.reconstituir(id, "jperez", "hash", Set.of(Rol.OPERADOR), customerId,
                EstadoUsuario.INACTIVO, 3, BLOQUEO, 7L);

        assertEquals(id, usuario.id());
        assertEquals("jperez", usuario.username());
        assertEquals(Set.of(Rol.OPERADOR), usuario.roles());
        assertEquals(customerId, usuario.customerId());
        assertEquals(EstadoUsuario.INACTIVO, usuario.estado());
        assertEquals(3, usuario.intentosFallidos());
        assertEquals(BLOQUEO, usuario.bloqueadoHasta());
        assertEquals(7L, usuario.version());
    }

    @Test
    void reconstituirTambienExigeAlMenosUnRol() {
        assertThrows(IllegalArgumentException.class, () -> Usuario.reconstituir(
                UUID.randomUUID(), "jperez", "hash", Set.of(), null, EstadoUsuario.ACTIVO, 0, null, 0L));
    }

    @Test
    void reconstituirExigeIdYEstado() {
        assertThrows(IllegalArgumentException.class, () -> Usuario.reconstituir(
                null, "jperez", "hash", Set.of(Rol.CLIENTE), null, EstadoUsuario.ACTIVO, 0, null, 0L));
        assertThrows(IllegalArgumentException.class, () -> Usuario.reconstituir(
                UUID.randomUUID(), "jperez", "hash", Set.of(Rol.CLIENTE), null, null, 0, null, 0L));
    }

    @Test
    void unUsuarioNuevoNoTieneVersionHastaQueSeGuarda() {
        Usuario usuario = Usuario.crear("jperez", "hash", Set.of(Rol.CLIENTE), null);

        assertEquals(null, usuario.version());

        usuario.asignarVersion(0L);

        assertEquals(0L, usuario.version());
    }
}
