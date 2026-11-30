package pe.fincore.audit_service.infrastructure.controllers;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import pe.fincore.audit_service.application.services.AuditoriaService;

@RestController
public class EventosController {

    private final AuditoriaService auditoria;
    private final ClaveInterna claveInterna;

    public EventosController(AuditoriaService auditoria, ClaveInterna claveInterna) {
        this.auditoria = auditoria;
        this.claveInterna = claveInterna;
    }

    @PostMapping("/eventos")
    public ResponseEntity<ResultadoRegistro> recibir(
            @RequestHeader(name = "X-Internal-Key", required = false) String clave,
            @RequestBody EventoRecibido evento) {
        claveInterna.exigir(clave);
        boolean nuevo = auditoria.registrar(evento.aRegistro());
        return ResponseEntity.status(nuevo ? HttpStatus.CREATED : HttpStatus.OK).body(new ResultadoRegistro(nuevo));
    }
}
