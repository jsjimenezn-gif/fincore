package pe.fincore.customer_service.infrastructure.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import pe.fincore.customer_service.application.services.ClienteService;
import pe.fincore.customer_service.domain.ports.ClienteRepository;
import pe.fincore.customer_service.domain.ports.VerificadorDeSaldos;

@Configuration
public class AplicacionConfig {

    @Bean
    ClienteService clienteService(ClienteRepository clientes, VerificadorDeSaldos saldos) {
        return new ClienteService(clientes, saldos);
    }
}
