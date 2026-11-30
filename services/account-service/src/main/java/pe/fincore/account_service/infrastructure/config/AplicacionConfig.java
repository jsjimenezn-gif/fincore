package pe.fincore.account_service.infrastructure.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import pe.fincore.account_service.application.services.CuentaService;
import pe.fincore.account_service.domain.ports.ConsultaDeCliente;
import pe.fincore.account_service.domain.ports.CuentaRepository;
import pe.fincore.account_service.domain.ports.GeneradorNumeroCuenta;

@Configuration
public class AplicacionConfig {

    @Bean
    CuentaService cuentaService(CuentaRepository cuentas, GeneradorNumeroCuenta generador, ConsultaDeCliente clientes) {
        return new CuentaService(cuentas, generador, clientes);
    }
}
