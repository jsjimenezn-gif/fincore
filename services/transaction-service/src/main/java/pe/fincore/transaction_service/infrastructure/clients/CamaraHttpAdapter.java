package pe.fincore.transaction_service.infrastructure.clients;

import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import pe.fincore.transaction_service.domain.model.Dinero;
import pe.fincore.transaction_service.domain.model.Moneda;
import pe.fincore.transaction_service.domain.model.RegistroRemoto;
import pe.fincore.transaction_service.domain.ports.CamaraInterbancaria;
import pe.fincore.transaction_service.domain.ports.CamaraNoDisponibleException;
import pe.fincore.transaction_service.domain.ports.EnvioACamara;
import pe.fincore.transaction_service.domain.ports.RespuestaDeCamara;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Habla con la cámara interbancaria por HTTP, con la clave interna. Ante cualquier duda, lanza el error: se reintenta. */
public class CamaraHttpAdapter implements CamaraInterbancaria {

    private static final Pattern OBJETO = Pattern.compile("\\{[^{}]*\\}");

    private final RestClient cliente;
    private final String claveInterna;

    public CamaraHttpAdapter(RestClient cliente, String claveInterna) {
        this.cliente = cliente;
        this.claveInterna = claveInterna;
    }

    @Override
    public void enviar(EnvioACamara envio) {
        String json = "{\"referencia\":\"" + envio.referencia() + "\",\"cciDestino\":\"" + envio.cciDestino().valor()
                + "\",\"monto\":" + envio.monto().monto().toPlainString() + ",\"moneda\":\""
                + envio.monto().moneda().name() + "\"}";
        try {
            cliente.post().uri("/envios").contentType(MediaType.APPLICATION_JSON)
                    .header("X-Internal-Key", claveInterna).body(json).retrieve().toBodilessEntity();
        } catch (RuntimeException e) {
            throw new CamaraNoDisponibleException(e);
        }
    }

    @Override
    public RespuestaDeCamara consultar(UUID referencia) {
        String cuerpo;
        try {
            cuerpo = cliente.get().uri("/envios/{ref}", referencia).header("X-Internal-Key", claveInterna)
                    .retrieve().body(String.class);
        } catch (RuntimeException e) {
            throw new CamaraNoDisponibleException(e);
        }
        try {
            return new RespuestaDeCamara(texto(cuerpo, "estado"), textoONulo(cuerpo, "motivo"));
        } catch (RuntimeException e) {
            throw new CamaraNoDisponibleException(e);
        }
    }

    @Override
    public List<RegistroRemoto> listarDelDia(LocalDate fecha) {
        String cuerpo;
        try {
            cuerpo = cliente.get().uri("/envios?fecha={fecha}", fecha).header("X-Internal-Key", claveInterna)
                    .retrieve().body(String.class);
        } catch (RuntimeException e) {
            throw new CamaraNoDisponibleException(e);
        }
        try {
            List<RegistroRemoto> registros = new ArrayList<>();
            Matcher objetos = OBJETO.matcher(cuerpo == null ? "" : cuerpo);
            while (objetos.find()) {
                String objeto = objetos.group();
                Moneda moneda = Moneda.valueOf(texto(objeto, "moneda"));
                BigDecimal monto = new BigDecimal(numero(objeto, "monto"));
                registros.add(new RegistroRemoto(UUID.fromString(texto(objeto, "referencia")), texto(objeto, "estado"),
                        new Dinero(monto, moneda)));
            }
            return registros;
        } catch (RuntimeException e) {
            throw new CamaraNoDisponibleException(e);
        }
    }

    // Se leen solo los campos necesarios, para no depender de la versión de la librería de JSON.
    private static String texto(String json, String campo) {
        Matcher m = Pattern.compile("\"" + campo + "\"\\s*:\\s*\"([^\"]*)\"").matcher(json == null ? "" : json);
        if (!m.find()) {
            throw new IllegalStateException("Falta el campo " + campo);
        }
        return m.group(1);
    }

    private static String textoONulo(String json, String campo) {
        Matcher m = Pattern.compile("\"" + campo + "\"\\s*:\\s*(null|\"([^\"]*)\")").matcher(json == null ? "" : json);
        return m.find() ? m.group(2) : null;
    }

    private static String numero(String json, String campo) {
        Matcher m = Pattern.compile("\"" + campo + "\"\\s*:\\s*([0-9.]+)").matcher(json == null ? "" : json);
        if (!m.find()) {
            throw new IllegalStateException("Falta el campo " + campo);
        }
        return m.group(1);
    }
}
