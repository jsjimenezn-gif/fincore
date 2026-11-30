package pe.fincore.interbank_service.infrastructure.controllers;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import pe.fincore.interbank_service.application.exceptions.EnvioNoEncontradoException;

@RestControllerAdvice
public class ManejadorErrores {

    @ExceptionHandler(ClaveInternaInvalidaException.class)
    ProblemDetail claveInvalida() {
        return problema(HttpStatus.UNAUTHORIZED, "No autorizado", "Clave interna inválida");
    }

    @ExceptionHandler(EnvioNoEncontradoException.class)
    ProblemDetail noEncontrado(EnvioNoEncontradoException e) {
        return problema(HttpStatus.NOT_FOUND, "No encontrado", e.getMessage());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ProblemDetail datoInvalido(IllegalArgumentException e) {
        return problema(HttpStatus.BAD_REQUEST, "Solicitud inválida", e.getMessage());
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
