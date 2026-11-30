package pe.fincore.account_service.infrastructure.controllers;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import pe.fincore.account_service.application.exceptions.ClienteNoPuedeAbrirCuentaException;
import pe.fincore.account_service.application.exceptions.CuentaNoEncontradaException;
import pe.fincore.account_service.domain.model.CuentaCerradaException;
import pe.fincore.account_service.domain.ports.ConflictoDeConcurrenciaException;
import pe.fincore.account_service.domain.ports.VerificacionDeClienteNoDisponibleException;

import java.util.List;

@RestControllerAdvice
public class ManejadorErrores {

    @ExceptionHandler(CuentaNoEncontradaException.class)
    ProblemDetail noEncontrada(CuentaNoEncontradaException e) {
        return problema(HttpStatus.NOT_FOUND, "Cuenta no encontrada", e.getMessage());
    }

    @ExceptionHandler(ClienteNoPuedeAbrirCuentaException.class)
    ProblemDetail clienteNoApto(ClienteNoPuedeAbrirCuentaException e) {
        return problema(HttpStatus.UNPROCESSABLE_ENTITY, "No se puede abrir la cuenta", e.getMessage());
    }

    @ExceptionHandler(VerificacionDeClienteNoDisponibleException.class)
    ProblemDetail verificacionNoDisponible() {
        return problema(HttpStatus.SERVICE_UNAVAILABLE, "Servicio no disponible",
                "No se pudo verificar al cliente en este momento. Inténtelo más tarde");
    }

    @ExceptionHandler(CuentaCerradaException.class)
    ProblemDetail cerrada(CuentaCerradaException e) {
        return problema(HttpStatus.CONFLICT, "Cuenta cerrada", e.getMessage());
    }

    @ExceptionHandler(ConflictoDeConcurrenciaException.class)
    ProblemDetail conflicto() {
        return problema(HttpStatus.CONFLICT, "Conflicto",
                "Hubo un conflicto al procesar la solicitud. Inténtelo nuevamente");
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
