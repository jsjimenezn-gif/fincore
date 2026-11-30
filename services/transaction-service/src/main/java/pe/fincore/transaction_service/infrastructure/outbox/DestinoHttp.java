package pe.fincore.transaction_service.infrastructure.outbox;

import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

public class DestinoHttp implements DestinoDeEventos {

    static final String CABECERA_CLAVE = "X-Internal-Key";

    private final String nombre;
    private final RestClient cliente;
    private final String claveInterna;

    public DestinoHttp(String nombre, RestClient cliente, String claveInterna) {
        this.nombre = nombre;
        this.cliente = cliente;
        this.claveInterna = claveInterna;
    }

    @Override
    public String nombre() {
        return nombre;
    }

    @Override
    public void entregar(String json) {
        cliente.post()
                .uri("/eventos")
                .contentType(MediaType.APPLICATION_JSON)
                .header(CABECERA_CLAVE, claveInterna)
                .body(json)
                .retrieve()
                .toBodilessEntity();
    }
}
