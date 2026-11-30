package pe.fincore.transaction_service.infrastructure.controllers;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import pe.fincore.transaction_service.application.usecases.CambiarMonedaUseCase;
import pe.fincore.transaction_service.application.usecases.CambiarMonedaUseCase.ComandoConversion;
import pe.fincore.transaction_service.application.usecases.CambiarMonedaUseCase.ComandoCotizacion;
import pe.fincore.transaction_service.application.usecases.CambiarMonedaUseCase.ResultadoConversion;
import pe.fincore.transaction_service.domain.model.ClaveIdempotencia;
import pe.fincore.transaction_service.domain.model.Cotizacion;
import pe.fincore.transaction_service.domain.model.Dinero;
import pe.fincore.transaction_service.domain.model.EstadoTransferencia;
import pe.fincore.transaction_service.domain.model.Transferencia;

@RestController
public class ConversionController {

    private final CambiarMonedaUseCase cambiar;

    public ConversionController(CambiarMonedaUseCase cambiar) {
        this.cambiar = cambiar;
    }

    @PostMapping("/cotizaciones")
    public ResponseEntity<CotizacionResponse> cotizar(@Valid @RequestBody CotizacionRequest solicitud) {
        Cotizacion cotizacion = cambiar.cotizar(new ComandoCotizacion(UsuarioActual.id(),
                new Dinero(solicitud.monto(), solicitud.monedaOrigen()), solicitud.monedaDestino()));
        return ResponseEntity.status(HttpStatus.CREATED).body(CotizacionResponse.de(cotizacion));
    }

    @PostMapping("/conversiones")
    public ResponseEntity<Object> convertir(
            @RequestHeader(name = OperacionController.CABECERA_CLAVE, required = false) String clave,
            @Valid @RequestBody ConversionRequest solicitud) {
        ResultadoConversion resultado = cambiar.convertir(new ComandoConversion(UsuarioActual.id(),
                new ClaveIdempotencia(clave), solicitud.cuentaOrigenId(), solicitud.cuentaDestinoId(),
                solicitud.cotizacionId()));
        Transferencia t = resultado.transferencia();
        if (t.estado() == EstadoTransferencia.RECHAZADA) {
            ProblemDetail problema = ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_ENTITY, t.motivo());
            problema.setTitle("Conversión rechazada");
            problema.setProperty("transferenciaId", t.id().toString());
            problema.setProperty("estado", t.estado().name());
            return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY)
                    .header(OperacionController.CABECERA_REPETIDA, String.valueOf(resultado.repetida()))
                    .body(problema);
        }
        HttpStatus estado = resultado.repetida() ? HttpStatus.OK : HttpStatus.CREATED;
        return ResponseEntity.status(estado)
                .header(OperacionController.CABECERA_REPETIDA, String.valueOf(resultado.repetida()))
                .header("Location", "/transferencias/" + t.id())
                .body(ConversionResponse.de(resultado));
    }
}
