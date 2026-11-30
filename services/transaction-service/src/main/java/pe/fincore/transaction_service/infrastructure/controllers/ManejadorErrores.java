package pe.fincore.transaction_service.infrastructure.controllers;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import pe.fincore.transaction_service.application.exceptions.ClaveReutilizadaException;
import pe.fincore.transaction_service.application.exceptions.CotizacionNoEncontradaException;
import pe.fincore.transaction_service.application.exceptions.CuentaNoEncontradaException;
import pe.fincore.transaction_service.application.exceptions.OperacionRechazadaException;
import pe.fincore.transaction_service.application.exceptions.TransferenciaNoEncontradaException;
import pe.fincore.transaction_service.domain.ports.CamaraNoDisponibleException;
import pe.fincore.transaction_service.domain.ports.VerificacionDeCuentaNoDisponibleException;

import java.util.List;

@RestControllerAdvice
public class ManejadorErrores {

    @ExceptionHandler({CuentaNoEncontradaException.class, TransferenciaNoEncontradaException.class,
            CotizacionNoEncontradaException.class})
    ProblemDetail noEncontrado(RuntimeException e) {
        return problema(HttpStatus.NOT_FOUND, "No encontrado", e.getMessage());
    }

    @ExceptionHandler(OperacionRechazadaException.class)
    ProblemDetail rechazada(OperacionRechazadaException e) {
        return problema(HttpStatus.UNPROCESSABLE_ENTITY, "Operación rechazada", e.getMessage());
    }

    @ExceptionHandler(ClaveReutilizadaException.class)
    ProblemDetail claveReutilizada(ClaveReutilizadaException e) {
        return problema(HttpStatus.UNPROCESSABLE_ENTITY, "Clave de idempotencia reutilizada", e.getMessage());
    }

    @ExceptionHandler(VerificacionDeCuentaNoDisponibleException.class)
    ProblemDetail verificacionNoDisponible() {
        return problema(HttpStatus.SERVICE_UNAVAILABLE, "Servicio no disponible",
                "No se pudo verificar la cuenta en este momento. No se movió dinero. Inténtelo más tarde");
    }

    @ExceptionHandler(CamaraNoDisponibleException.class)
    ProblemDetail camaraNoDisponible() {
        return problema(HttpStatus.SERVICE_UNAVAILABLE, "Servicio no disponible",
                "No se pudo consultar la cámara interbancaria en este momento. Inténtelo más tarde");
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ProblemDetail datoInvalido(IllegalArgumentException e) {
        return problema(HttpStatus.BAD_REQUEST, "Solicitud inválida", e.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail camposInvalidos(MethodArgumentNotValidException e) {
        List<String> campos = e.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getField).distinct().sorted().toList();
        ProblemDetail problema = problema(HttpStatus.BAD_REQUEST, "Solicitud inválida",
                "La solicitud tiene campos inválidos");
        problema.setProperty("campos", campos);
        return problema;
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class,
            MissingServletRequestParameterException.class})
    ProblemDetail cuerpoOParametroInvalido() {
        return problema(HttpStatus.BAD_REQUEST, "Solicitud inválida",
                "El formato de la solicitud o de uno de sus valores no es válido");
    }

    private ProblemDetail problema(HttpStatus estado, String titulo, String detalle) {
        ProblemDetail problema = ProblemDetail.forStatusAndDetail(estado, detalle);
        problema.setTitle(titulo);
        return problema;
    }
}
