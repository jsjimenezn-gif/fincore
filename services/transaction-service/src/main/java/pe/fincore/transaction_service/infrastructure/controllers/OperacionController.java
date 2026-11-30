package pe.fincore.transaction_service.infrastructure.controllers;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import pe.fincore.transaction_service.application.usecases.ConsultarUseCase;
import pe.fincore.transaction_service.application.usecases.OperarDineroUseCase;
import pe.fincore.transaction_service.application.usecases.OperarDineroUseCase.ComandoDeposito;
import pe.fincore.transaction_service.application.usecases.OperarDineroUseCase.ComandoRetiro;
import pe.fincore.transaction_service.application.usecases.OperarDineroUseCase.ComandoTransferencia;
import pe.fincore.transaction_service.application.usecases.OperarDineroUseCase.ResultadoOperacion;
import pe.fincore.transaction_service.domain.model.ClaveIdempotencia;
import pe.fincore.transaction_service.domain.model.Dinero;
import pe.fincore.transaction_service.domain.model.EstadoTransferencia;
import pe.fincore.transaction_service.domain.model.Transferencia;

import java.util.List;
import java.util.UUID;

@RestController
public class OperacionController {

    static final String CABECERA_CLAVE = "Idempotency-Key";
    static final String CABECERA_REPETIDA = "Idempotent-Replayed";

    private final OperarDineroUseCase operar;
    private final ConsultarUseCase consultar;

    public OperacionController(OperarDineroUseCase operar, ConsultarUseCase consultar) {
        this.operar = operar;
        this.consultar = consultar;
    }

    @PostMapping("/depositos")
    public ResponseEntity<Object> depositar(@RequestHeader(name = CABECERA_CLAVE, required = false) String clave,
                                            @Valid @RequestBody OperacionRequest solicitud) {
        return responder(operar.depositar(new ComandoDeposito(UsuarioActual.id(), new ClaveIdempotencia(clave),
                solicitud.cuentaId(), new Dinero(solicitud.monto(), solicitud.moneda()))));
    }

    @PostMapping("/retiros")
    public ResponseEntity<Object> retirar(@RequestHeader(name = CABECERA_CLAVE, required = false) String clave,
                                          @Valid @RequestBody OperacionRequest solicitud) {
        return responder(operar.retirar(new ComandoRetiro(UsuarioActual.id(), new ClaveIdempotencia(clave),
                solicitud.cuentaId(), new Dinero(solicitud.monto(), solicitud.moneda()))));
    }

    @PostMapping("/transferencias")
    public ResponseEntity<Object> transferir(@RequestHeader(name = CABECERA_CLAVE, required = false) String clave,
                                             @Valid @RequestBody TransferenciaRequest solicitud) {
        return responder(operar.transferir(new ComandoTransferencia(UsuarioActual.id(), new ClaveIdempotencia(clave),
                solicitud.cuentaOrigenId(), solicitud.cuentaDestinoId(),
                new Dinero(solicitud.monto(), solicitud.moneda()))));
    }

    @GetMapping("/transferencias/{id}")
    public TransferenciaResponse transferencia(@PathVariable UUID id) {
        return TransferenciaResponse.de(consultar.transferencia(id));
    }

    @GetMapping("/saldos/{cuentaId}")
    public SaldoResponse saldo(@PathVariable UUID cuentaId) {
        return SaldoResponse.de(consultar.saldo(cuentaId));
    }

    @GetMapping("/saldos/{cuentaId}/movimientos")
    public List<MovimientoResponse> movimientos(@PathVariable UUID cuentaId,
                                                @RequestParam(required = false) Long antesDe,
                                                @RequestParam(defaultValue = "20") int limite) {
        return consultar.movimientos(cuentaId, antesDe, limite).stream().map(MovimientoResponse::de).toList();
    }

    private ResponseEntity<Object> responder(ResultadoOperacion resultado) {
        Transferencia t = resultado.transferencia();
        if (t.estado() == EstadoTransferencia.RECHAZADA) {
            ProblemDetail problema = ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_ENTITY, t.motivo());
            problema.setTitle("Operación rechazada");
            problema.setProperty("transferenciaId", t.id().toString());
            problema.setProperty("estado", t.estado().name());
            return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY)
                    .header(CABECERA_REPETIDA, String.valueOf(resultado.repetida()))
                    .body(problema);
        }
        HttpStatus estado = resultado.repetida() ? HttpStatus.OK : HttpStatus.CREATED;
        return ResponseEntity.status(estado)
                .header(CABECERA_REPETIDA, String.valueOf(resultado.repetida()))
                .header("Location", "/transferencias/" + t.id())
                .body(TransferenciaResponse.de(t));
    }
}
