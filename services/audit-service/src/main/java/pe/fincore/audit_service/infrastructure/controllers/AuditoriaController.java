package pe.fincore.audit_service.infrastructure.controllers;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import pe.fincore.audit_service.application.services.AuditoriaService;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/auditoria")
public class AuditoriaController {

    private final AuditoriaService auditoria;

    public AuditoriaController(AuditoriaService auditoria) {
        this.auditoria = auditoria;
    }

    @GetMapping
    public List<RegistroResponse> consultar(@RequestParam(required = false) UUID actorId,
                                            @RequestParam(required = false) UUID cuentaId,
                                            @RequestParam(required = false) UUID transferenciaId,
                                            @RequestParam(defaultValue = "50") int limite) {
        return auditoria.consultar(actorId, cuentaId, transferenciaId, limite).stream().map(RegistroResponse::de).toList();
    }
}
