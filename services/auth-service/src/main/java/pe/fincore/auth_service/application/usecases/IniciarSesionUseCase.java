package pe.fincore.auth_service.application.usecases;

import pe.fincore.auth_service.domain.model.TokenAcceso;

public interface IniciarSesionUseCase {

    TokenAcceso ejecutar(Comando comando);

    record Comando(String username, String password) {
    }
}
