package pe.fincore.customer_service.domain.model;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClienteTest {

    private static final Documento DNI = new Documento(TipoDocumento.DNI, "45678912");
    private static final Correo CORREO = new Correo("ana@correo.pe");
    private static final Telefono TELEFONO = new Telefono("987654321");

    private Cliente nuevoCliente() {
        return Cliente.registrar(DNI, "Ana María", "Pérez Soto", CORREO, TELEFONO);
    }

    @Test
    void unClienteNuevoQuedaActivoYSinVersion() {
        Cliente cliente = nuevoCliente();

        assertTrue(cliente.estaActivo());
        assertEquals(EstadoCliente.ACTIVO, cliente.estado());
        assertNull(cliente.version());
    }

    @Test
    void losNombresSeLimpianDeEspaciosSobrantes() {
        Cliente cliente = Cliente.registrar(DNI, "  Ana   María ", " Pérez  Soto", CORREO, TELEFONO);

        assertEquals("Ana María", cliente.nombres());
        assertEquals("Pérez Soto", cliente.apellidos());
    }

    @Test
    void exigeNombresApellidosYDemasDatos() {
        assertThrows(IllegalArgumentException.class, () -> Cliente.registrar(DNI, " ", "Pérez", CORREO, TELEFONO));
        assertThrows(IllegalArgumentException.class, () -> Cliente.registrar(DNI, "Ana", null, CORREO, TELEFONO));
        assertThrows(IllegalArgumentException.class, () -> Cliente.registrar(null, "Ana", "Pérez", CORREO, TELEFONO));
        assertThrows(IllegalArgumentException.class, () -> Cliente.registrar(DNI, "Ana", "Pérez", null, TELEFONO));
        assertThrows(IllegalArgumentException.class, () -> Cliente.registrar(DNI, "Ana", "Pérez", CORREO, null));
    }

    @Test
    void rechazaNombresDemasiadoLargos() {
        String largo = "a".repeat(81);
        assertThrows(IllegalArgumentException.class, () -> Cliente.registrar(DNI, largo, "Pérez", CORREO, TELEFONO));
    }

    @Test
    void actualizaElContactoDeUnClienteActivo() {
        Cliente cliente = nuevoCliente();

        cliente.actualizarContacto(new Correo("nuevo@correo.pe"), new Telefono("912345678"));

        assertEquals("nuevo@correo.pe", cliente.correo().valor());
        assertEquals("912345678", cliente.telefono().valor());
    }

    @Test
    void unClienteInactivoNoPuedeActualizarSuContacto() {
        Cliente cliente = nuevoCliente();
        cliente.desactivar();

        assertThrows(ClienteInactivoException.class,
                () -> cliente.actualizarContacto(new Correo("nuevo@correo.pe"), TELEFONO));
        assertEquals("ana@correo.pe", cliente.correo().valor());
    }

    @Test
    void desactivarEsIdempotente() {
        Cliente cliente = nuevoCliente();

        cliente.desactivar();
        cliente.desactivar();

        assertFalse(cliente.estaActivo());
        assertEquals(EstadoCliente.INACTIVO, cliente.estado());
    }

    @Test
    void reconstituirConservaElEstadoGuardado() {
        UUID id = UUID.randomUUID();

        Cliente cliente = Cliente.reconstituir(id, DNI, "Ana", "Pérez", CORREO, TELEFONO,
                EstadoCliente.INACTIVO, 4L);

        assertEquals(id, cliente.id());
        assertEquals(EstadoCliente.INACTIVO, cliente.estado());
        assertEquals(4L, cliente.version());
    }

    @Test
    void reconstituirTambienExigeIdYEstado() {
        assertThrows(IllegalArgumentException.class, () -> Cliente.reconstituir(
                null, DNI, "Ana", "Pérez", CORREO, TELEFONO, EstadoCliente.ACTIVO, 0L));
        assertThrows(IllegalArgumentException.class, () -> Cliente.reconstituir(
                UUID.randomUUID(), DNI, "Ana", "Pérez", CORREO, TELEFONO, null, 0L));
    }
}
