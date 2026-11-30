package pe.fincore.customer_service.infrastructure.controllers;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import pe.fincore.customer_service.application.exceptions.ClienteConSaldoException;
import pe.fincore.customer_service.application.exceptions.ClienteNoEncontradoException;
import pe.fincore.customer_service.application.exceptions.ClienteYaExisteException;
import pe.fincore.customer_service.domain.model.ClienteInactivoException;
import pe.fincore.customer_service.domain.ports.ConflictoDeConcurrenciaException;

import java.util.List;

@RestControllerAdvice
public class ManejadorErrores {

    @ExceptionHandler(ClienteNoEncontradoException.class)
    ProblemDetail noEncontrado(ClienteNoEncontradoException e) {
        return problema(HttpStatus.NOT_FOUND, "Cliente no encontrado", e.getMessage());
    }

    @ExceptionHandler(ClienteYaExisteException.class)
    ProblemDetail yaExiste(ClienteYaExisteException e) {
        return problema(HttpStatus.CONFLICT, "Cliente duplicado", e.getMessage());
    }

    @ExceptionHandler(ClienteInactivoException.class)
    ProblemDetail inactivo(ClienteInactivoException e) {
        return problema(HttpStatus.CONFLICT, "Cliente inactivo", e.getMessage());
    }

    @ExceptionHandler(ClienteConSaldoException.class)
    ProblemDetail conSaldo(ClienteConSaldoException e) {
        return problema(HttpStatus.CONFLICT, "Cliente con saldo", e.getMessage());
    }

    @ExceptionHandler(ConflictoDeConcurrenciaException.class)
    ProblemDetail conflicto() {
        return problema(HttpStatus.CONFLICT, "Conflicto",
                "Hubo un conflicto al procesar la solicitud. Inténtelo nuevamente");
    }

    // Los mensajes del dominio están escritos para el usuario (por ejemplo, «El número de documento no tiene...»).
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

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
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
