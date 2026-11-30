package pe.fincore.customer_service.application.services;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import pe.fincore.customer_service.application.exceptions.ClienteConSaldoException;
import pe.fincore.customer_service.application.exceptions.ClienteNoEncontradoException;
import pe.fincore.customer_service.application.exceptions.ClienteYaExisteException;
import pe.fincore.customer_service.application.usecases.ActualizarContactoUseCase.ComandoContacto;
import pe.fincore.customer_service.application.usecases.RegistrarClienteUseCase.ComandoRegistro;
import pe.fincore.customer_service.domain.model.Cliente;
import pe.fincore.customer_service.domain.model.Correo;
import pe.fincore.customer_service.domain.model.Documento;
import pe.fincore.customer_service.domain.model.Telefono;
import pe.fincore.customer_service.domain.model.TipoDocumento;
import pe.fincore.customer_service.domain.ports.ClienteRepository;
import pe.fincore.customer_service.domain.ports.VerificadorDeSaldos;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ClienteServiceTest {

    private static final Documento DNI = new Documento(TipoDocumento.DNI, "45678912");

    private ClienteRepository clientes;
    private VerificadorDeSaldos saldos;
    private ClienteService servicio;

    @BeforeEach
    void preparar() {
        clientes = mock(ClienteRepository.class);
        saldos = mock(VerificadorDeSaldos.class);
        servicio = new ClienteService(clientes, saldos);
    }

    private ComandoRegistro comandoValido() {
        return new ComandoRegistro(TipoDocumento.DNI, "45678912", "Ana María", "Pérez Soto",
                "ana@correo.pe", "987654321");
    }

    private Cliente clienteExistente() {
        return Cliente.registrar(DNI, "Ana", "Pérez", new Correo("ana@correo.pe"), new Telefono("987654321"));
    }

    @Test
    void registrarGuardaYDevuelveUnClienteActivo() {
        when(clientes.buscarPorDocumento(DNI)).thenReturn(Optional.empty());

        Cliente cliente = servicio.registrar(comandoValido());

        assertTrue(cliente.estaActivo());
        verify(clientes).guardar(cliente);
    }

    @Test
    void registrarConUnDocumentoQueYaExisteLanzaYNoGuarda() {
        when(clientes.buscarPorDocumento(DNI)).thenReturn(Optional.of(clienteExistente()));

        assertThrows(ClienteYaExisteException.class, () -> servicio.registrar(comandoValido()));

        verify(clientes, never()).guardar(any());
    }

    @Test
    void registrarConDatosInvalidosNiSiquieraConsultaLaBaseDeDatos() {
        ComandoRegistro dniCorto = new ComandoRegistro(TipoDocumento.DNI, "123", "Ana", "Pérez",
                "ana@correo.pe", "987654321");

        assertThrows(IllegalArgumentException.class, () -> servicio.registrar(dniCorto));

        verifyNoInteractions(clientes);
    }

    @Test
    void consultarUnIdInexistenteLanzaNoEncontrado() {
        UUID id = UUID.randomUUID();
        when(clientes.buscarPorId(id)).thenReturn(Optional.empty());

        assertThrows(ClienteNoEncontradoException.class, () -> servicio.porId(id));
    }

    @Test
    void actualizarContactoGuardaLosNuevosDatos() {
        Cliente cliente = clienteExistente();
        when(clientes.buscarPorId(cliente.id())).thenReturn(Optional.of(cliente));

        Cliente actualizado = servicio.actualizar(
                new ComandoContacto(cliente.id(), "nuevo@correo.pe", "912345678"));

        assertEquals("nuevo@correo.pe", actualizado.correo().valor());
        verify(clientes).guardar(cliente);
    }

    @Test
    void desactivarSinSaldoDesactivaYGuarda() {
        Cliente cliente = clienteExistente();
        when(clientes.buscarPorId(cliente.id())).thenReturn(Optional.of(cliente));
        when(saldos.tieneSaldo(cliente.id())).thenReturn(false);

        servicio.desactivar(cliente.id());

        assertFalse(cliente.estaActivo());
        verify(clientes).guardar(cliente);
    }

    @Test
    void desactivarConSaldoLanzaYElClienteSigueActivo() {
        Cliente cliente = clienteExistente();
        when(clientes.buscarPorId(cliente.id())).thenReturn(Optional.of(cliente));
        when(saldos.tieneSaldo(cliente.id())).thenReturn(true);

        assertThrows(ClienteConSaldoException.class, () -> servicio.desactivar(cliente.id()));

        assertTrue(cliente.estaActivo());
        verify(clientes, never()).guardar(any());
    }

    @Test
    void siNoSePuedeVerificarElSaldoElClienteNoSeDesactiva() {
        Cliente cliente = clienteExistente();
        when(clientes.buscarPorId(cliente.id())).thenReturn(Optional.of(cliente));
        when(saldos.tieneSaldo(cliente.id())).thenThrow(new IllegalStateException("sin respuesta"));

        assertThrows(IllegalStateException.class, () -> servicio.desactivar(cliente.id()));

        assertTrue(cliente.estaActivo());
        verify(clientes, never()).guardar(any());
    }

    @Test
    void desactivarUnClienteYaInactivoNoVuelveAConsultarSaldos() {
        Cliente cliente = clienteExistente();
        cliente.desactivar();
        when(clientes.buscarPorId(cliente.id())).thenReturn(Optional.of(cliente));

        servicio.desactivar(cliente.id());

        verifyNoInteractions(saldos);
        verify(clientes, never()).guardar(any());
    }
}
