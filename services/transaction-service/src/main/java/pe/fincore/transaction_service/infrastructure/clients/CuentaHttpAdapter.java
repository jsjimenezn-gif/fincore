package pe.fincore.transaction_service.infrastructure.clients;

import org.springframework.http.HttpHeaders;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import pe.fincore.transaction_service.domain.model.Moneda;
import pe.fincore.transaction_service.domain.model.TipoCuenta;
import pe.fincore.transaction_service.domain.ports.CuentaGateway;
import pe.fincore.transaction_service.domain.ports.DatosDeCuenta;
import pe.fincore.transaction_service.domain.ports.VerificacionDeCuentaNoDisponibleException;

import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Le pregunta a account-service por HTTP, reenviando el pase de quien hace la solicitud. Ante la duda, falla. */
public class CuentaHttpAdapter implements CuentaGateway {

    private final RestClient cliente;
    private final Supplier<String> tokenActual;

    public CuentaHttpAdapter(RestClient cliente, Supplier<String> tokenActual) {
        this.cliente = cliente;
        this.tokenActual = tokenActual;
    }

    @Override
    public Optional<DatosDeCuenta> consultar(UUID cuentaId) {
        String token = tokenActual.get();
        if (token == null || token.isBlank()) {
            throw new VerificacionDeCuentaNoDisponibleException(
                    new IllegalStateException("No hay un token que reenviar a account-service"));
        }
        String cuerpo;
        try {
            cuerpo = cliente.get()
                    .uri("/cuentas/{id}", cuentaId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .retrieve()
                    .body(String.class);
        } catch (HttpClientErrorException.NotFound e) {
            return Optional.empty();
        } catch (RuntimeException e) {
            throw new VerificacionDeCuentaNoDisponibleException(e);
        }
        return Optional.of(interpretar(cuentaId, cuerpo));
    }

    private DatosDeCuenta interpretar(UUID cuentaId, String cuerpo) {
        try {
            UUID clienteId = UUID.fromString(campo(cuerpo, "clienteId"));
            Moneda moneda = Moneda.valueOf(campo(cuerpo, "moneda"));
            TipoCuenta tipo = TipoCuenta.valueOf(campo(cuerpo, "tipo"));
            boolean activa = "ACTIVA".equals(campo(cuerpo, "estado"));
            return new DatosDeCuenta(cuentaId, clienteId, moneda, tipo, activa);
        } catch (RuntimeException e) {
            throw new VerificacionDeCuentaNoDisponibleException(e);
        }
    }

    // Se leen solo los campos necesarios, para no depender de la versión de la librería de JSON.
    private static String campo(String cuerpo, String nombre) {
        if (cuerpo == null) {
            throw new IllegalStateException("Respuesta vacía de account-service");
        }
        Matcher coincidencia = Pattern.compile("\"" + nombre + "\"\\s*:\\s*\"([^\"]+)\"").matcher(cuerpo);
        if (!coincidencia.find()) {
            throw new IllegalStateException("Falta el campo " + nombre + " en la respuesta de account-service");
        }
        return coincidencia.group(1);
    }
}
