package pe.fincore.auth_service.application.services;

import com.nimbusds.jose.jwk.RSAKey;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import pe.fincore.auth_service.TestcontainersConfiguration;
import pe.fincore.auth_service.application.exceptions.CredencialesInvalidasException;
import pe.fincore.auth_service.application.exceptions.CuentaBloqueadaException;
import pe.fincore.auth_service.application.usecases.IniciarSesionUseCase;
import pe.fincore.auth_service.application.usecases.IniciarSesionUseCase.Comando;
import pe.fincore.auth_service.domain.model.Rol;
import pe.fincore.auth_service.domain.model.TokenAcceso;
import pe.fincore.auth_service.domain.model.Usuario;
import pe.fincore.auth_service.domain.ports.ConflictoDeConcurrenciaException;
import pe.fincore.auth_service.domain.ports.PasswordHasher;
import pe.fincore.auth_service.domain.ports.UsuarioRepository;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Import(TestcontainersConfiguration.class)
@SpringBootTest(properties = "fincore.security.bcrypt-costo=4")
class IniciarSesionIntegracionTest {

    private static final String CLAVE = "Clave-123";

    @Autowired
    private IniciarSesionUseCase iniciarSesion;
    @Autowired
    private UsuarioRepository repositorio;
    @Autowired
    private PasswordHasher hasher;
    @Autowired
    private RSAKey claveJwt;

    private String usernameUnico() {
        return "u-" + UUID.randomUUID().toString().substring(0, 8);
    }

    private Usuario crearUsuario(String username) {
        Usuario usuario = Usuario.crear(username, hasher.hashear(CLAVE), Set.of(Rol.CLIENTE), null);
        repositorio.guardar(usuario);
        return usuario;
    }

    @Test
    void unLoginExitosoEmiteUnTokenVerificableConLaClavePublica() throws Exception {
        String username = usernameUnico();
        Usuario usuario = crearUsuario(username);

        TokenAcceso token = iniciarSesion.ejecutar(new Comando(username, CLAVE));

        Jwt jwt = NimbusJwtDecoder.withPublicKey(claveJwt.toRSAPublicKey()).build().decode(token.valor());
        assertEquals(usuario.id().toString(), jwt.getSubject());
        assertEquals(List.of("CLIENTE"), jwt.getClaimAsStringList("roles"));
    }

    @Test
    void cincoFallosBloqueanLaCuentaYLaClaveCorrectaYaNoSirve() {
        String username = usernameUnico();
        crearUsuario(username);

        for (int i = 0; i < 5; i++) {
            assertThrows(CredencialesInvalidasException.class,
                    () -> iniciarSesion.ejecutar(new Comando(username, "mala")));
        }

        assertThrows(CuentaBloqueadaException.class,
                () -> iniciarSesion.ejecutar(new Comando(username, CLAVE)));
        assertNotNull(repositorio.buscarPorUsername(username).orElseThrow().bloqueadoHasta());
    }

    @Test
    void unLoginExitosoReiniciaLosIntentosEnLaBaseDeDatos() {
        String username = usernameUnico();
        crearUsuario(username);
        for (int i = 0; i < 2; i++) {
            assertThrows(CredencialesInvalidasException.class,
                    () -> iniciarSesion.ejecutar(new Comando(username, "mala")));
        }
        assertEquals(2, repositorio.buscarPorUsername(username).orElseThrow().intentosFallidos());

        iniciarSesion.ejecutar(new Comando(username, CLAVE));

        assertEquals(0, repositorio.buscarPorUsername(username).orElseThrow().intentosFallidos());
    }

    @Test
    void losIntentosFallidosSimultaneosNoSePierden() throws Exception {
        String username = usernameUnico();
        crearUsuario(username);
        int hilos = 4;
        ExecutorService pool = Executors.newFixedThreadPool(hilos);
        CountDownLatch salida = new CountDownLatch(1);
        AtomicInteger invalidas = new AtomicInteger();
        AtomicInteger conflictos = new AtomicInteger();
        List<Future<?>> futuros = new ArrayList<>();

        for (int i = 0; i < hilos; i++) {
            futuros.add(pool.submit(() -> {
                salida.await();
                try {
                    iniciarSesion.ejecutar(new Comando(username, "mala"));
                } catch (CredencialesInvalidasException e) {
                    invalidas.incrementAndGet();
                } catch (ConflictoDeConcurrenciaException e) {
                    conflictos.incrementAndGet();
                }
                return null;
            }));
        }
        salida.countDown();
        for (Future<?> futuro : futuros) {
            futuro.get(30, TimeUnit.SECONDS);
        }
        pool.shutdown();

        Usuario leido = repositorio.buscarPorUsername(username).orElseThrow();
        assertTrue(invalidas.get() >= 1);
        assertEquals(hilos, invalidas.get() + conflictos.get());
        // Cada fallo que se informó al cliente quedó contado: no se perdió ninguna actualización.
        assertEquals(invalidas.get(), leido.intentosFallidos());
    }
}
