package pe.fincore.transaction_service.infrastructure.controllers;

import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import pe.fincore.transaction_service.application.usecases.ConciliarUseCase;
import pe.fincore.transaction_service.application.usecases.OperarDineroUseCase.ResultadoOperacion;
import pe.fincore.transaction_service.application.usecases.OperarInterbancarioUseCase;
import pe.fincore.transaction_service.application.usecases.OperarInterbancarioUseCase.ComandoInterbancario;
import pe.fincore.transaction_service.domain.model.CciDestino;
import pe.fincore.transaction_service.domain.model.ClaveIdempotencia;
import pe.fincore.transaction_service.domain.model.Dinero;
import pe.fincore.transaction_service.domain.model.EstadoTransferencia;
import pe.fincore.transaction_service.domain.model.Transferencia;

import java.time.LocalDate;

@RestController
public class InterbancariaController {

    private final OperarInterbancarioUseCase operar;
    private final ConciliarUseCase conciliar;

    public InterbancariaController(OperarInterbancarioUseCase operar, ConciliarUseCase conciliar) {
        this.operar = operar;
        this.conciliar = conciliar;
    }

    /** 202 Accepted: la operación quedó EN_PROCESO; el resultado final se consulta en GET /transferencias/{id}. */
    @PostMapping("/transferencias-interbancarias")
    public ResponseEntity<Object> transferir(
            @RequestHeader(name = OperacionController.CABECERA_CLAVE, required = false) String clave,
            @Valid @RequestBody InterbancariaRequest solicitud) {
        ResultadoOperacion resultado = operar.solicitar(new ComandoInterbancario(UsuarioActual.id(),
                new ClaveIdempotencia(clave), solicitud.cuentaOrigenId(), new CciDestino(solicitud.cciDestino()),
                new Dinero(solicitud.monto(), solicitud.moneda())));
        Transferencia t = resultado.transferencia();
        if (t.estado() == EstadoTransferencia.RECHAZADA) {
            ProblemDetail problema = ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_ENTITY, t.motivo());
            problema.setTitle("Operación rechazada");
            problema.setProperty("transferenciaId", t.id().toString());
            problema.setProperty("estado", t.estado().name());
            return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY)
                    .header(OperacionController.CABECERA_REPETIDA, String.valueOf(resultado.repetida()))
                    .body(problema);
        }
        HttpStatus estado = resultado.repetida() ? HttpStatus.OK : HttpStatus.ACCEPTED;
        return ResponseEntity.status(estado)
                .header(OperacionController.CABECERA_REPETIDA, String.valueOf(resultado.repetida()))
                .header("Location", "/transferencias/" + t.id())
                .body(TransferenciaResponse.de(t));
    }

    @GetMapping("/conciliaciones/interbancarias")
    public ReporteResponse conciliar(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha) {
        return ReporteResponse.de(conciliar.conciliar(fecha));
    }
}
