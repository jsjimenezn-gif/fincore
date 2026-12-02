package pe.fincore.api_gateway.seguridad;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class LimiteDeIntentosDeLoginTest {

    private final AtomicReference<Instant> ahora = new AtomicReference<>(Instant.parse("2026-12-01T10:00:00Z"));
    private final Clock reloj = new Clock() {
        @Override public ZoneOffset getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId zona) { return this; }
        @Override public Instant instant() { return ahora.get(); }
    };
    private final LimiteDeIntentosDeLogin limite = new LimiteDeIntentosDeLogin(3, reloj);

    @Test
    void dejaPasarHastaElLimiteYLuegoResponde429ConRetryAfter() throws Exception {
        for (int i = 0; i < 3; i++) {
            assertEquals(200, login("10.0.0.1").getStatus());
        }
        MockHttpServletResponse bloqueada = login("10.0.0.1");
        assertEquals(429, bloqueada.getStatus());
        assertEquals("60", bloqueada.getHeader("Retry-After"));
    }

    @Test
    void cadaDireccionTieneSuPropioConteo() throws Exception {
        for (int i = 0; i < 4; i++) {
            login("10.0.0.1");
        }
        assertEquals(200, login("10.0.0.2").getStatus());
    }

    @Test
    void alPasarElMinutoSeVuelveAPermitir() throws Exception {
        for (int i = 0; i < 4; i++) {
            login("10.0.0.1");
        }
        ahora.set(ahora.get().plusSeconds(60));
        assertEquals(200, login("10.0.0.1").getStatus());
    }

    @Test
    void noAfectaAOtrasRutas() throws Exception {
        for (int i = 0; i < 10; i++) {
            MockHttpServletRequest peticion = new MockHttpServletRequest("GET", "/cuentas");
            peticion.setRemoteAddr("10.0.0.1");
            MockFilterChain cadena = new MockFilterChain();
            limite.doFilter(peticion, new MockHttpServletResponse(), cadena);
            assertEquals(peticion, cadena.getRequest());
        }
    }

    @Test
    void unaPeticionBloqueadaNoLlegaAAuth() throws Exception {
        for (int i = 0; i < 3; i++) {
            login("10.0.0.1");
        }
        MockHttpServletRequest peticion = new MockHttpServletRequest("POST", "/auth/login");
        peticion.setRemoteAddr("10.0.0.1");
        MockFilterChain cadena = new MockFilterChain();
        limite.doFilter(peticion, new MockHttpServletResponse(), cadena);
        assertNull(cadena.getRequest());
    }

    private MockHttpServletResponse login(String ip) throws Exception {
        MockHttpServletRequest peticion = new MockHttpServletRequest("POST", "/auth/login");
        peticion.setRemoteAddr(ip);
        MockHttpServletResponse respuesta = new MockHttpServletResponse();
        limite.doFilter(peticion, respuesta, new MockFilterChain());
        return respuesta;
    }
}
