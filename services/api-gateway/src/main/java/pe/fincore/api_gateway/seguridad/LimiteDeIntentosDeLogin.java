package pe.fincore.api_gateway.seguridad;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Limita cuántas veces por minuto se puede intentar iniciar sesión desde una misma dirección IP.
 * Sin este freno, alguien podría probar miles de claves seguidas o bloquear a propósito las cuentas de otros
 * (auth-service bloquea un usuario tras varios intentos fallidos). Al pasarse del límite responde 429.
 *
 * El conteo vive en la memoria de cada réplica del gateway: con varias réplicas, el límite real se multiplica.
 * En Azure se complementa con la regla de límite de peticiones del firewall de aplicaciones (WAF).
 */
public class LimiteDeIntentosDeLogin extends OncePerRequestFilter {

    static final String RUTA_LOGIN = "/auth/login";
    private static final Duration VENTANA = Duration.ofMinutes(1);
    private static final int MAX_DIRECCIONES_RECORDADAS = 10_000;

    private final int maxIntentosPorMinuto;
    private final Clock reloj;
    private final Map<String, Ventana> ventanas = new ConcurrentHashMap<>();

    public LimiteDeIntentosDeLogin(int maxIntentosPorMinuto, Clock reloj) {
        if (maxIntentosPorMinuto < 1) {
            throw new IllegalArgumentException("El máximo de intentos por minuto debe ser al menos 1");
        }
        this.maxIntentosPorMinuto = maxIntentosPorMinuto;
        this.reloj = reloj;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest peticion) {
        return !(HttpMethod.POST.matches(peticion.getMethod()) && RUTA_LOGIN.equals(peticion.getRequestURI()));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest peticion, HttpServletResponse respuesta, FilterChain cadena)
            throws ServletException, IOException {
        long ahora = reloj.millis();
        if (ventanas.size() > MAX_DIRECCIONES_RECORDADAS) {
            ventanas.values().removeIf(v -> v.vencida(ahora));
        }
        // La dirección real del cliente. Detrás de un balanceador, Spring la toma de X-Forwarded-For si se configura
        // server.forward-headers-strategy=native (solo cuando el balanceador es de confianza).
        Ventana ventana = ventanas.compute(peticion.getRemoteAddr(),
                (ip, actual) -> actual == null || actual.vencida(ahora) ? new Ventana(ahora) : actual.sumar());
        if (ventana.intentos() > maxIntentosPorMinuto) {
            long segundos = Math.max(1, (ventana.inicio() + VENTANA.toMillis() - ahora + 999) / 1000);
            respuesta.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            respuesta.setHeader("Retry-After", String.valueOf(segundos));
            respuesta.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
            respuesta.getWriter().write("{\"title\":\"Demasiados intentos\",\"status\":429,"
                    + "\"detail\":\"Demasiados intentos de inicio de sesión. Espera un momento y vuelve a intentarlo.\"}");
            return;
        }
        cadena.doFilter(peticion, respuesta);
    }

    private record Ventana(long inicio, int intentos) {
        Ventana(long inicio) {
            this(inicio, 1);
        }

        Ventana sumar() {
            return new Ventana(inicio, intentos + 1);
        }

        boolean vencida(long ahora) {
            return ahora - inicio >= VENTANA.toMillis();
        }
    }
}
