package pe.fincore.account_service;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import pe.fincore.account_service.domain.ports.ConsultaDeCliente;
import pe.fincore.account_service.domain.ports.EstadoDelCliente;
import pe.fincore.account_service.domain.ports.VerificacionDeClienteNoDisponibleException;

import java.util.UUID;

/** «customer-service de mentira» para las pruebas de la API: responde según el identificador que se le pregunte. */
@TestConfiguration
public class ClientesDePrueba {

    public static final UUID CLIENTE_ACTIVO = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
    public static final UUID CLIENTE_INACTIVO = UUID.fromString("00000000-0000-0000-0000-0000000000a2");
    public static final UUID CLIENTE_SIN_RESPUESTA = UUID.fromString("00000000-0000-0000-0000-0000000000a3");

    @Bean
    @Primary
    ConsultaDeCliente consultaDeClienteDePrueba() {
        return clienteId -> {
            if (CLIENTE_ACTIVO.equals(clienteId)) {
                return EstadoDelCliente.ACTIVO;
            }
            if (CLIENTE_INACTIVO.equals(clienteId)) {
                return EstadoDelCliente.INACTIVO;
            }
            if (CLIENTE_SIN_RESPUESTA.equals(clienteId)) {
                throw new VerificacionDeClienteNoDisponibleException(new IllegalStateException("simulado"));
            }
            return EstadoDelCliente.NO_EXISTE;
        };
    }
}
