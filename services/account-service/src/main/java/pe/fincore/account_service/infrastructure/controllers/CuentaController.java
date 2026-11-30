package pe.fincore.account_service.infrastructure.controllers;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import pe.fincore.account_service.application.usecases.AbrirCuentaUseCase;
import pe.fincore.account_service.application.usecases.AbrirCuentaUseCase.ComandoApertura;
import pe.fincore.account_service.application.usecases.BloquearCuentaUseCase;
import pe.fincore.account_service.application.usecases.ConsultarCuentaUseCase;
import pe.fincore.account_service.application.usecases.DesbloquearCuentaUseCase;
import pe.fincore.account_service.domain.model.Cuenta;

import java.net.URI;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/cuentas")
public class CuentaController {

    private final AbrirCuentaUseCase abrir;
    private final ConsultarCuentaUseCase consultar;
    private final BloquearCuentaUseCase bloquear;
    private final DesbloquearCuentaUseCase desbloquear;

    public CuentaController(AbrirCuentaUseCase abrir, ConsultarCuentaUseCase consultar,
                            BloquearCuentaUseCase bloquear, DesbloquearCuentaUseCase desbloquear) {
        this.abrir = abrir;
        this.consultar = consultar;
        this.bloquear = bloquear;
        this.desbloquear = desbloquear;
    }

    @PostMapping
    public ResponseEntity<CuentaResponse> abrir(@Valid @RequestBody AbrirCuentaRequest solicitud) {
        Cuenta cuenta = abrir.abrir(new ComandoApertura(solicitud.clienteId(), solicitud.tipo(), solicitud.moneda()));
        return ResponseEntity.created(URI.create("/cuentas/" + cuenta.id())).body(CuentaResponse.de(cuenta));
    }

    @GetMapping("/{id}")
    public CuentaResponse porId(@PathVariable UUID id) {
        return CuentaResponse.de(consultar.porId(id));
    }

    @GetMapping("/por-numero")
    public CuentaResponse porNumero(@RequestParam String numero) {
        return CuentaResponse.de(consultar.porNumero(numero));
    }

    @GetMapping
    public List<CuentaResponse> delCliente(@RequestParam UUID clienteId) {
        return consultar.delCliente(clienteId).stream().map(CuentaResponse::de).toList();
    }

    @PostMapping("/{id}/bloquear")
    public CuentaResponse bloquear(@PathVariable UUID id, @Valid @RequestBody BloquearCuentaRequest solicitud) {
        return CuentaResponse.de(bloquear.bloquear(id, solicitud.motivo()));
    }

    @PostMapping("/{id}/desbloquear")
    public CuentaResponse desbloquear(@PathVariable UUID id) {
        return CuentaResponse.de(desbloquear.desbloquear(id));
    }
}
