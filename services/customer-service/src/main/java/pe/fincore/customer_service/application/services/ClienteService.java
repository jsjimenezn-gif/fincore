package pe.fincore.customer_service.application.services;

import pe.fincore.customer_service.application.exceptions.ClienteConSaldoException;
import pe.fincore.customer_service.application.exceptions.ClienteNoEncontradoException;
import pe.fincore.customer_service.application.exceptions.ClienteYaExisteException;
import pe.fincore.customer_service.application.usecases.ActualizarContactoUseCase;
import pe.fincore.customer_service.application.usecases.ConsultarClienteUseCase;
import pe.fincore.customer_service.application.usecases.DesactivarClienteUseCase;
import pe.fincore.customer_service.application.usecases.RegistrarClienteUseCase;
import pe.fincore.customer_service.domain.model.Cliente;
import pe.fincore.customer_service.domain.model.Correo;
import pe.fincore.customer_service.domain.model.Documento;
import pe.fincore.customer_service.domain.model.Telefono;
import pe.fincore.customer_service.domain.model.TipoDocumento;
import pe.fincore.customer_service.domain.ports.ClienteRepository;
import pe.fincore.customer_service.domain.ports.VerificadorDeSaldos;

import java.util.UUID;

public class ClienteService implements RegistrarClienteUseCase, ConsultarClienteUseCase,
        ActualizarContactoUseCase, DesactivarClienteUseCase {

    private final ClienteRepository clientes;
    private final VerificadorDeSaldos saldos;

    public ClienteService(ClienteRepository clientes, VerificadorDeSaldos saldos) {
        this.clientes = clientes;
        this.saldos = saldos;
    }

    @Override
    public Cliente registrar(ComandoRegistro comando) {
        Documento documento = new Documento(comando.tipoDocumento(), comando.numeroDocumento());
        Correo correo = new Correo(comando.correo());
        Telefono telefono = new Telefono(comando.telefono());

        if (clientes.buscarPorDocumento(documento).isPresent()) {
            throw new ClienteYaExisteException();
        }
        Cliente cliente = Cliente.registrar(documento, comando.nombres(), comando.apellidos(), correo, telefono);
        clientes.guardar(cliente);
        return cliente;
    }

    @Override
    public Cliente porId(UUID id) {
        return clientes.buscarPorId(id).orElseThrow(ClienteNoEncontradoException::new);
    }

    @Override
    public Cliente porDocumento(TipoDocumento tipo, String numero) {
        Documento documento = new Documento(tipo, numero);
        return clientes.buscarPorDocumento(documento).orElseThrow(ClienteNoEncontradoException::new);
    }

    @Override
    public Cliente actualizar(ComandoContacto comando) {
        Cliente cliente = porId(comando.id());
        cliente.actualizarContacto(new Correo(comando.correo()), new Telefono(comando.telefono()));
        clientes.guardar(cliente);
        return cliente;
    }

    @Override
    public void desactivar(UUID id) {
        Cliente cliente = porId(id);
        if (!cliente.estaActivo()) {
            return;
        }
        if (saldos.tieneSaldo(id)) {
            throw new ClienteConSaldoException();
        }
        cliente.desactivar();
        clientes.guardar(cliente);
    }
}
