package pe.fincore.auth_service.application.services;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import pe.fincore.auth_service.application.exceptions.CredencialesInvalidasException;
import pe.fincore.auth_service.application.exceptions.CuentaBloqueadaException;
import pe.fincore.auth_service.application.usecases.IniciarSesionUseCase.Comando;
import pe.fincore.auth_service.domain.model.Rol;
import pe.fincore.auth_service.domain.model.TokenAcceso;
import pe.fincore.auth_service.domain.model.Usuario;
import pe.fincore.auth_service.domain.ports.ConflictoDeConcurrenciaException;
import pe.fincore.auth_service.domain.ports.EmisorToken;
import pe.fincore.auth_service.domain.ports.PasswordHasher;
import pe.fincore.auth_service.domain.ports.Reloj;
import pe.fincore.auth_service.domain.ports.UsuarioRepository;

import java.time.Instant;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class IniciarSesionServiceTest {

    private static final Instant AHORA = Instant.parse("2026-11-28T10:00:00Z");
    private static final TokenAcceso TOKEN = new TokenAcceso("token-de-prueba", AHORA.plusSeconds(900));

    private UsuarioRepository repositorio;
    private PasswordHasher hasher;
    private EmisorToken emisor;
    private IniciarSesionService servicio;
    private Usuario usuario;

    @BeforeEach
    void preparar() {
        repositorio = mock(UsuarioRepository.class);
        hasher = mock(PasswordHasher.class);
        emisor = mock(EmisorToken.class);
        Reloj reloj = () -> AHORA;
        servicio = new IniciarSesionService(repositorio, hasher, emisor, reloj);

        usuario = Usuario.crear("jperez", "hash-guardado", Set.of(Rol.CLIENTE), null);
        when(repositorio.buscarPorUsername("jperez")).thenReturn(Optional.of(usuario));
    }

    @Test
    void conCredencialesCorrectasEmiteToken() {
        when(hasher.coincide("clave-correcta", "hash-guardado")).thenReturn(true);
        when(emisor.emitir(usuario, AHORA)).thenReturn(TOKEN);

        TokenAcceso resultado = servicio.ejecutar(new Comando("jperez", "clave-correcta"));

        assertEquals(TOKEN, resultado);
        verify(repositorio).guardar(usuario);
    }

    @Test
    void elUsernameSeNormalizaAntesDeBuscar() {
        when(hasher.coincide("clave-correcta", "hash-guardado")).thenReturn(true);
        when(emisor.emitir(usuario, AHORA)).thenReturn(TOKEN);

        servicio.ejecutar(new Comando("  JPerez ", "clave-correcta"));

        verify(repositorio).buscarPorUsername("jperez");
    }

    @Test
    void conUsuarioInexistenteRechazaSinRevelarQueNoExiste() {
        when(repositorio.buscarPorUsername("fantasma")).thenReturn(Optional.empty());

        assertThrows(CredencialesInvalidasException.class,
                () -> servicio.ejecutar(new Comando("fantasma", "cualquiera")));

        verify(repositorio, never()).guardar(any());
        verifyNoInteractions(emisor);
    }

    @Test
    void conClaveIncorrectaRegistraElIntentoFallido() {
        when(hasher.coincide("mala", "hash-guardado")).thenReturn(false);

        assertThrows(CredencialesInvalidasException.class,
                () -> servicio.ejecutar(new Comando("jperez", "mala")));

        assertEquals(1, usuario.intentosFallidos());
        verify(repositorio).guardar(usuario);
        verifyNoInteractions(emisor);
    }

    @Test
    void despuesDeCincoFallosBloqueaYNoVerificaLaClave() {
        when(hasher.coincide(any(), any())).thenReturn(false);
        for (int i = 0; i < 5; i++) {
            assertThrows(CredencialesInvalidasException.class,
                    () -> servicio.ejecutar(new Comando("jperez", "mala")));
        }
        reset(hasher);

        assertThrows(CuentaBloqueadaException.class,
                () -> servicio.ejecutar(new Comando("jperez", "clave-correcta")));

        verifyNoInteractions(hasher);
        verifyNoInteractions(emisor);
    }

    @Test
    void unUsuarioDesactivadoSeTrataComoCredencialesInvalidas() {
        usuario.desactivar();

        assertThrows(CredencialesInvalidasException.class,
                () -> servicio.ejecutar(new Comando("jperez", "clave-correcta")));

        verifyNoInteractions(hasher);
        verifyNoInteractions(emisor);
    }

    @Test
    void unLoginExitosoReiniciaLosIntentosFallidos() {
        when(hasher.coincide("mala", "hash-guardado")).thenReturn(false);
        when(hasher.coincide("clave-correcta", "hash-guardado")).thenReturn(true);
        when(emisor.emitir(usuario, AHORA)).thenReturn(TOKEN);
        assertThrows(CredencialesInvalidasException.class,
                () -> servicio.ejecutar(new Comando("jperez", "mala")));

        servicio.ejecutar(new Comando("jperez", "clave-correcta"));

        assertEquals(0, usuario.intentosFallidos());
    }

    @Test
    void reintentaCuandoHayConflictoDeConcurrenciaAlGuardar() {
        when(hasher.coincide("mala", "hash-guardado")).thenReturn(false);
        doThrow(new ConflictoDeConcurrenciaException()).doNothing().when(repositorio).guardar(any());

        assertThrows(CredencialesInvalidasException.class,
                () -> servicio.ejecutar(new Comando("jperez", "mala")));

        verify(repositorio, times(2)).guardar(usuario);
    }

    @Test
    void despuesDeTresConflictosSeguidosPropagaElConflicto() {
        when(hasher.coincide("mala", "hash-guardado")).thenReturn(false);
        doThrow(new ConflictoDeConcurrenciaException()).when(repositorio).guardar(any());

        assertThrows(ConflictoDeConcurrenciaException.class,
                () -> servicio.ejecutar(new Comando("jperez", "mala")));

        verify(repositorio, times(3)).guardar(usuario);
    }
}
