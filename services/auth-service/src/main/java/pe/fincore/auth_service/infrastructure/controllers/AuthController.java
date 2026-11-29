package pe.fincore.auth_service.infrastructure.controllers;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import pe.fincore.auth_service.application.usecases.IniciarSesionUseCase;
import pe.fincore.auth_service.application.usecases.IniciarSesionUseCase.Comando;
import pe.fincore.auth_service.domain.model.TokenAcceso;

@RestController
@RequestMapping("/auth")
public class AuthController {

    private final IniciarSesionUseCase iniciarSesion;

    public AuthController(IniciarSesionUseCase iniciarSesion) {
        this.iniciarSesion = iniciarSesion;
    }

    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest solicitud) {
        TokenAcceso token = iniciarSesion.ejecutar(new Comando(solicitud.username(), solicitud.password()));
        return new LoginResponse(token.valor(), "Bearer", token.expiraEn().toString());
    }
}
