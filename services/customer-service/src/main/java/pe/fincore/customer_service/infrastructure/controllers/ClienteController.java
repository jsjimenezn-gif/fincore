package pe.fincore.customer_service.infrastructure.controllers;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import pe.fincore.customer_service.application.usecases.ActualizarContactoUseCase;
import pe.fincore.customer_service.application.usecases.ActualizarContactoUseCase.ComandoContacto;
import pe.fincore.customer_service.application.usecases.ConsultarClienteUseCase;
import pe.fincore.customer_service.application.usecases.DesactivarClienteUseCase;
import pe.fincore.customer_service.application.usecases.RegistrarClienteUseCase;
import pe.fincore.customer_service.application.usecases.RegistrarClienteUseCase.ComandoRegistro;
import pe.fincore.customer_service.domain.model.Cliente;
import pe.fincore.customer_service.domain.model.TipoDocumento;

import java.net.URI;
import java.util.UUID;

@RestController
@RequestMapping("/clientes")
public class ClienteController {

    private final RegistrarClienteUseCase registrar;
    private final ConsultarClienteUseCase consultar;
    private final ActualizarContactoUseCase actualizar;
    private final DesactivarClienteUseCase desactivar;

    public ClienteController(RegistrarClienteUseCase registrar, ConsultarClienteUseCase consultar,
                             ActualizarContactoUseCase actualizar, DesactivarClienteUseCase desactivar) {
        this.registrar = registrar;
        this.consultar = consultar;
        this.actualizar = actualizar;
        this.desactivar = desactivar;
    }

    @PostMapping
    public ResponseEntity<ClienteResponse> registrar(@Valid @RequestBody RegistrarClienteRequest solicitud) {
        Cliente cliente = registrar.registrar(new ComandoRegistro(solicitud.tipoDocumento(),
                solicitud.numeroDocumento(), solicitud.nombres(), solicitud.apellidos(),
                solicitud.correo(), solicitud.telefono()));
        return ResponseEntity.created(URI.create("/clientes/" + cliente.id())).body(ClienteResponse.de(cliente));
    }

    @GetMapping("/{id}")
    public ClienteResponse porId(@PathVariable UUID id) {
        return ClienteResponse.de(consultar.porId(id));
    }

    @GetMapping("/por-documento")
    public ClienteResponse porDocumento(@RequestParam TipoDocumento tipo, @RequestParam String numero) {
        return ClienteResponse.de(consultar.porDocumento(tipo, numero));
    }

    @PutMapping("/{id}/contacto")
    public ClienteResponse actualizarContacto(@PathVariable UUID id,
                                              @Valid @RequestBody ActualizarContactoRequest solicitud) {
        return ClienteResponse.de(actualizar.actualizar(
                new ComandoContacto(id, solicitud.correo(), solicitud.telefono())));
    }

    @PostMapping("/{id}/desactivar")
    public ResponseEntity<Void> desactivar(@PathVariable UUID id) {
        desactivar.desactivar(id);
        return ResponseEntity.noContent().build();
    }
}
