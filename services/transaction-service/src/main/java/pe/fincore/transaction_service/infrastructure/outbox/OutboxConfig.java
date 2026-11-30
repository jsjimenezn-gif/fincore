package pe.fincore.transaction_service.infrastructure.outbox;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;

@Configuration
@EnableScheduling
public class OutboxConfig {

    @Bean
    DestinoDeEventos destinoAuditoria(RestClient.Builder constructor,
                                      @Value("${fincore.interno.clave}") String clave) {
        return new DestinoHttp("auditoria", crearCliente(constructor, "http://audit-service"), clave);
    }

    @Bean
    DestinoDeEventos destinoNotificaciones(RestClient.Builder constructor,
                                           @Value("${fincore.interno.clave}") String clave) {
        return new DestinoHttp("notificaciones", crearCliente(constructor, "http://notification-service"), clave);
    }

    @Bean
    PublicadorDeOutbox publicadorDeOutbox(OutboxJdbcAdapter outbox, List<DestinoDeEventos> destinos,
                                          @Value("${fincore.outbox.lote:50}") int lote,
                                          @Value("${fincore.outbox.max-intentos:10}") int maxIntentos) {
        return new PublicadorDeOutbox(outbox, destinos, lote, maxIntentos);
    }

    // Se clona el constructor: es compartido y cada destino necesita su propia dirección base.
    private RestClient crearCliente(RestClient.Builder constructor, String direccion) {
        HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
        JdkClientHttpRequestFactory fabrica = new JdkClientHttpRequestFactory(http);
        fabrica.setReadTimeout(Duration.ofSeconds(3));
        return constructor.clone().baseUrl(direccion).requestFactory(fabrica).build();
    }
}
