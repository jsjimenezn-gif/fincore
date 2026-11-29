package pe.fincore.auth_service.application.services;

import pe.fincore.auth_service.application.exceptions.CredencialesInvalidasException;
import pe.fincore.auth_service.application.exceptions.CuentaBloqueadaException;
import pe.fincore.auth_service.application.usecases.IniciarSesionUseCase;
import pe.fincore.auth_service.domain.model.EstadoUsuario;
import pe.fincore.auth_service.domain.model.TokenAcceso;
import pe.fincore.auth_service.domain.model.Usuario;
import pe.fincore.auth_service.domain.ports.ConflictoDeConcurrenciaException;
import pe.fincore.auth_service.domain.ports.EmisorToken;
import pe.fincore.auth_service.domain.ports.PasswordHasher;
import pe.fincore.auth_service.domain.ports.Reloj;
import pe.fincore.auth_service.domain.ports.UsuarioRepository;

import java.time.Instant;

public class IniciarSesionService implements IniciarSesionUseCase {

    static final int MAX_INTENTOS_POR_CONFLICTO = 3;

    private final UsuarioRepository usuarios;
    private final PasswordHasher hasher;
    private final EmisorToken emisorToken;
    private final Reloj reloj;

    public IniciarSesionService(UsuarioRepository usuarios, PasswordHasher hasher,
                                EmisorToken emisorToken, Reloj reloj) {
        this.usuarios = usuarios;
        this.hasher = hasher;
        this.emisorToken = emisorToken;
        this.reloj = reloj;
    }

    @Override
    public TokenAcceso ejecutar(Comando comando) {
        for (int intento = 1; ; intento++) {
            try {
                return iniciarSesion(comando);
            } catch (ConflictoDeConcurrenciaException e) {
                // Otra petición modificó al usuario a la vez: se vuelve a leer y se reintenta.
                if (intento >= MAX_INTENTOS_POR_CONFLICTO) {
                    throw e;
                }
            }
        }
    }

    private TokenAcceso iniciarSesion(Comando comando) {
        if (comando.username() == null || comando.password() == null) {
            throw new CredencialesInvalidasException();
        }
        Instant ahora = reloj.ahora();
        String username = Usuario.normalizarUsername(comando.username());

        Usuario usuario = usuarios.buscarPorUsername(username)
                .orElseThrow(CredencialesInvalidasException::new);

        if (usuario.estado() != EstadoUsuario.ACTIVO) {
            throw new CredencialesInvalidasException();
        }
        if (usuario.estaBloqueado(ahora)) {
            throw new CuentaBloqueadaException(usuario.bloqueadoHasta());
        }
        if (!hasher.coincide(comando.password(), usuario.passwordHash())) {
            usuario.registrarIntentoFallido(ahora);
            usuarios.guardar(usuario);
            throw new CredencialesInvalidasException();
        }

        usuario.registrarLoginExitoso();
        usuarios.guardar(usuario);
        return emisorToken.emitir(usuario, ahora);
    }
}
