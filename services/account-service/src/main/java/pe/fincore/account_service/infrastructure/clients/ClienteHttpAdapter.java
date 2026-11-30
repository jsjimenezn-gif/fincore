package pe.fincore.account_service.infrastructure.clients;

import org.springframework.http.HttpHeaders;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import pe.fincore.account_service.domain.ports.ConsultaDeCliente;
import pe.fincore.account_service.domain.ports.EstadoDelCliente;
import pe.fincore.account_service.domain.ports.VerificacionDeClienteNoDisponibleException;

import java.util.UUID;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Le pregunta a customer-service por HTTP. Reenvía el pase de quien hace la solicitud.
 * Ante CUALQUIER duda (no responde, tarda demasiado, rechaza el pase, respuesta rara) lanza
 * VerificacionDeClienteNoDisponibleException: es preferible no abrir una cuenta a abrirla por error.
 */
public class ClienteHttpAdapter implements ConsultaDeCliente {

    // Se lee solo el campo «estado» para no depender de la versión de la librería de JSON.
    private static final Pattern ESTADO = Pattern.compile("\"estado\"\\s*:\\s*\"([A-Z_]+)\"");

    private final RestClient cliente;
    private final Supplier<String> tokenActual;

    public ClienteHttpAdapter(RestClient cliente, Supplier<String> tokenActual) {
        this.cliente = cliente;
        this.tokenActual = tokenActual;
    }

    @Override
    public EstadoDelCliente consultar(UUID clienteId) {
        String token = tokenActual.get();
        if (token == null || token.isBlank()) {
            throw new VerificacionDeClienteNoDisponibleException(
                    new IllegalStateException("No hay un token que reenviar a customer-service"));
        }
        String cuerpo;
        try {
            cuerpo = cliente.get()
                    .uri("/clientes/{id}", clienteId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .retrieve()
                    .body(String.class);
        } catch (HttpClientErrorException.NotFound e) {
            return EstadoDelCliente.NO_EXISTE;
        } catch (RuntimeException e) {
            throw new VerificacionDeClienteNoDisponibleException(e);
        }
        return interpretar(cuerpo);
    }

    private EstadoDelCliente interpretar(String cuerpo) {
        Matcher coincidencia = cuerpo == null ? null : ESTADO.matcher(cuerpo);
        if (coincidencia == null || !coincidencia.find()) {
            throw new VerificacionDeClienteNoDisponibleException(
                    new IllegalStateException("Respuesta inesperada de customer-service"));
        }
        return switch (coincidencia.group(1)) {
            case "ACTIVO" -> EstadoDelCliente.ACTIVO;
            case "INACTIVO" -> EstadoDelCliente.INACTIVO;
            default -> throw new VerificacionDeClienteNoDisponibleException(
                    new IllegalStateException("Estado de cliente desconocido: " + coincidencia.group(1)));
        };
    }
}
