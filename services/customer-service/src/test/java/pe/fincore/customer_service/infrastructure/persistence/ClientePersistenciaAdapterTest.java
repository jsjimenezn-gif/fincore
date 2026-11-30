package pe.fincore.customer_service.infrastructure.persistence;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import pe.fincore.customer_service.TestcontainersConfiguration;
import pe.fincore.customer_service.application.exceptions.ClienteYaExisteException;
import pe.fincore.customer_service.domain.model.Cliente;
import pe.fincore.customer_service.domain.model.Correo;
import pe.fincore.customer_service.domain.model.Documento;
import pe.fincore.customer_service.domain.model.EstadoCliente;
import pe.fincore.customer_service.domain.model.Telefono;
import pe.fincore.customer_service.domain.model.TipoDocumento;
import pe.fincore.customer_service.domain.ports.ClienteRepository;
import pe.fincore.customer_service.domain.ports.ConflictoDeConcurrenciaException;

import java.util.concurrent.ThreadLocalRandom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
class ClientePersistenciaAdapterTest {

    @Autowired
    private ClienteRepository repositorio;

    private Documento dniAleatorio() {
        String numero = String.format("%08d", ThreadLocalRandom.current().nextInt(100_000_000));
        return new Documento(TipoDocumento.DNI, numero);
    }

    private Cliente nuevoCliente(Documento documento) {
        return Cliente.registrar(documento, "Ana María", "Pérez Soto",
                new Correo("ana@correo.pe"), new Telefono("987654321"));
    }

    @Test
    void guardaYRecuperaPorIdYPorDocumento() {
        Documento documento = dniAleatorio();
        Cliente cliente = nuevoCliente(documento);

        repositorio.guardar(cliente);

        Cliente porId = repositorio.buscarPorId(cliente.id()).orElseThrow();
        Cliente porDocumento = repositorio.buscarPorDocumento(documento).orElseThrow();
        assertEquals(cliente.id(), porId.id());
        assertEquals(cliente.id(), porDocumento.id());
        assertEquals("Ana María", porId.nombres());
        assertEquals("ana@correo.pe", porId.correo().valor());
        assertEquals(EstadoCliente.ACTIVO, porId.estado());
    }

    @Test
    void buscarAlgoQueNoExisteDevuelveVacio() {
        assertTrue(repositorio.buscarPorDocumento(dniAleatorio()).isEmpty());
    }

    @Test
    void laBaseDeDatosNoPermiteDosClientesConElMismoDocumento() {
        Documento documento = dniAleatorio();
        repositorio.guardar(nuevoCliente(documento));

        assertThrows(ClienteYaExisteException.class, () -> repositorio.guardar(nuevoCliente(documento)));
    }

    @Test
    void cadaActualizacionIncrementaLaVersion() {
        Cliente cliente = nuevoCliente(dniAleatorio());
        repositorio.guardar(cliente);
        assertNotNull(cliente.version());
        long primera = cliente.version();

        cliente.actualizarContacto(new Correo("otro@correo.pe"), new Telefono("911111111"));
        repositorio.guardar(cliente);

        assertEquals(primera + 1, cliente.version());
    }

    @Test
    void dosActualizacionesConLaMismaVersionProvocanConflicto() {
        Cliente original = nuevoCliente(dniAleatorio());
        repositorio.guardar(original);
        Cliente copiaA = repositorio.buscarPorId(original.id()).orElseThrow();
        Cliente copiaB = repositorio.buscarPorId(original.id()).orElseThrow();

        copiaA.actualizarContacto(new Correo("a@correo.pe"), new Telefono("922222222"));
        repositorio.guardar(copiaA);
        copiaB.actualizarContacto(new Correo("b@correo.pe"), new Telefono("933333333"));

        assertThrows(ConflictoDeConcurrenciaException.class, () -> repositorio.guardar(copiaB));
        assertEquals("a@correo.pe", repositorio.buscarPorId(original.id()).orElseThrow().correo().valor());
    }
}
