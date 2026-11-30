package pe.fincore.transaction_service.infrastructure.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import pe.fincore.transaction_service.application.services.OperacionesDeDinero;
import pe.fincore.transaction_service.domain.ports.AcumuladoDiarioRepository;
import pe.fincore.transaction_service.domain.ports.CuentaGateway;
import pe.fincore.transaction_service.domain.ports.EjecutorTransaccional;
import pe.fincore.transaction_service.domain.ports.IdempotenciaRepository;
import pe.fincore.transaction_service.domain.ports.LedgerRepository;
import pe.fincore.transaction_service.domain.ports.LimiteRepository;
import pe.fincore.transaction_service.domain.ports.RegistroDeEventos;
import pe.fincore.transaction_service.domain.ports.Reloj;
import pe.fincore.transaction_service.domain.ports.TransferenciaRepository;

import java.time.Instant;

@Configuration
public class AplicacionConfig {

    @Bean
    Reloj reloj() {
        return Instant::now;
    }

    @Bean
    OperacionesDeDinero operacionesDeDinero(LedgerRepository ledger, TransferenciaRepository transferencias,
                                            IdempotenciaRepository idempotencia, AcumuladoDiarioRepository acumulados,
                                            LimiteRepository limites, CuentaGateway cuentas,
                                            EjecutorTransaccional transaccion, Reloj reloj, RegistroDeEventos eventos) {
        return new OperacionesDeDinero(ledger, transferencias, idempotencia, acumulados, limites, cuentas,
                transaccion, reloj, eventos);
    }
}
