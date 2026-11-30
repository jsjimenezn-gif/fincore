package pe.fincore.transaction_service.infrastructure.clients;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import pe.fincore.transaction_service.domain.ports.CamaraInterbancaria;

import java.net.http.HttpClient;
import java.time.Duration;

@Configuration
public class CamaraConfig {

    @Bean
    CamaraInterbancaria camaraInterbancaria(RestClient.Builder constructor,
                                            @Value("${fincore.interno.clave}") String claveInterna) {
        HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
        JdkClientHttpRequestFactory fabrica = new JdkClientHttpRequestFactory(http);
        fabrica.setReadTimeout(Duration.ofSeconds(3));
        RestClient cliente = constructor.clone().baseUrl("http://interbank-service").requestFactory(fabrica).build();
        return new CamaraHttpAdapter(cliente, claveInterna);
    }
}
