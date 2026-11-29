package pe.fincore.auth_service.infrastructure.controllers;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import pe.fincore.auth_service.application.exceptions.CredencialesInvalidasException;
import pe.fincore.auth_service.application.exceptions.CuentaBloqueadaException;
import pe.fincore.auth_service.domain.ports.ConflictoDeConcurrenciaException;
import pe.fincore.auth_service.domain.ports.Reloj;

import java.time.Duration;
import java.util.List;

@RestControllerAdvice
public class ManejadorErrores {

    private final Reloj reloj;

    public ManejadorErrores(Reloj reloj) {
        this.reloj = reloj;
    }

    @ExceptionHandler(CredencialesInvalidasException.class)
    ProblemDetail credencialesInvalidas() {
        ProblemDetail problema = ProblemDetail.forStatusAndDetail(
                HttpStatus.UNAUTHORIZED, "Usuario o contraseña incorrectos");
        problema.setTitle("Credenciales inválidas");
        return problema;
    }

    @ExceptionHandler(CuentaBloqueadaException.class)
    ResponseEntity<ProblemDetail> cuentaBloqueada(CuentaBloqueadaException e) {
        long segundos = Math.max(1, Duration.between(reloj.ahora(), e.bloqueadoHasta()).getSeconds());
        ProblemDetail problema = ProblemDetail.forStatusAndDetail(
                HttpStatus.TOO_MANY_REQUESTS, "La cuenta está bloqueada temporalmente por intentos fallidos");
        problema.setTitle("Cuenta bloqueada");
        problema.setProperty("bloqueadoHasta", e.bloqueadoHasta().toString());
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(segundos))
                .body(problema);
    }

    @ExceptionHandler(ConflictoDeConcurrenciaException.class)
    ProblemDetail conflicto() {
        ProblemDetail problema = ProblemDetail.forStatusAndDetail(
                HttpStatus.CONFLICT, "Hubo un conflicto al procesar la solicitud. Inténtelo nuevamente");
        problema.setTitle("Conflicto");
        return problema;
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail solicitudInvalida(MethodArgumentNotValidException e) {
        // Solo se informan los NOMBRES de los campos inválidos, nunca sus valores (podrían ser claves).
        List<String> campos = e.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getField)
                .distinct()
                .sorted()
                .toList();
        ProblemDetail problema = ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST, "La solicitud tiene campos inválidos");
        problema.setTitle("Solicitud inválida");
        problema.setProperty("campos", campos);
        return problema;
    }
}
