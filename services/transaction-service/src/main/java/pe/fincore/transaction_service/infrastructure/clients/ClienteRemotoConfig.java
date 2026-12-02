package pe.fincore.transaction_service.infrastructure.clients;

import io.micrometer.observation.ObservationRegistry;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import pe.fincore.transaction_service.domain.ports.CuentaGateway;

import java.net.http.HttpClient;
import java.time.Duration;

@Configuration
public class ClienteRemotoConfig {

    /** «@LoadBalanced»: la dirección «account-service» se traduce a una dirección real usando Eureka. */
    @Bean
    @LoadBalanced
    RestClient.Builder constructorDeClientesBalanceado(ObjectProvider<ObservationRegistry> registro) {
        // Con el registro de observaciones, cada llamada a otro servicio lleva el traceId (cabecera «traceparent»)
        // y la traza se puede seguir de punta a punta.
        return RestClient.builder().observationRegistry(registro.getIfAvailable(() -> ObservationRegistry.NOOP));
    }

    @Bean
    CuentaGateway cuentaGateway(RestClient.Builder constructor) {
        HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
        JdkClientHttpRequestFactory fabrica = new JdkClientHttpRequestFactory(http);
        fabrica.setReadTimeout(Duration.ofSeconds(3));
        RestClient cliente = constructor.clone().baseUrl("http://account-service").requestFactory(fabrica).build();
        return new CuentaHttpAdapter(cliente, TokenDeLaPeticion::actual);
    }
}
