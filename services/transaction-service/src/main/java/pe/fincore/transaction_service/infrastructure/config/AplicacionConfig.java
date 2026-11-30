package pe.fincore.transaction_service.infrastructure.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import pe.fincore.transaction_service.application.services.AvanceDeInterbancarias;
import pe.fincore.transaction_service.application.services.ConciliacionDeInterbancarias;
import pe.fincore.transaction_service.application.services.ConversionDeMoneda;
import pe.fincore.transaction_service.application.services.OperacionesDeDinero;
import pe.fincore.transaction_service.application.services.TransferenciasInterbancarias;
import pe.fincore.transaction_service.domain.ports.AcumuladoDiarioRepository;
import pe.fincore.transaction_service.domain.ports.CamaraInterbancaria;
import pe.fincore.transaction_service.domain.ports.InterbancariaRepository;
import pe.fincore.transaction_service.domain.ports.CotizacionRepository;
import pe.fincore.transaction_service.domain.ports.CuentaGateway;
import pe.fincore.transaction_service.domain.ports.EjecutorTransaccional;
import pe.fincore.transaction_service.domain.ports.IdempotenciaRepository;
import pe.fincore.transaction_service.domain.ports.LedgerRepository;
import pe.fincore.transaction_service.domain.ports.LimiteRepository;
import pe.fincore.transaction_service.domain.ports.ProveedorDeTipoDeCambio;
import pe.fincore.transaction_service.domain.ports.RegistroDeEventos;
import pe.fincore.transaction_service.domain.ports.Reloj;
import pe.fincore.transaction_service.domain.ports.TransferenciaRepository;

import java.time.Duration;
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

    @Bean
    ConversionDeMoneda conversionDeMoneda(LedgerRepository ledger, TransferenciaRepository transferencias,
                                          IdempotenciaRepository idempotencia, AcumuladoDiarioRepository acumulados,
                                          LimiteRepository limites, CuentaGateway cuentas,
                                          CotizacionRepository cotizaciones, ProveedorDeTipoDeCambio proveedor,
                                          EjecutorTransaccional transaccion, Reloj reloj, RegistroDeEventos eventos,
                                          @Value("${fincore.cambio.vigencia-cotizacion-segundos:60}") long segundos) {
        return new ConversionDeMoneda(ledger, transferencias, idempotencia, acumulados, limites, cuentas, cotizaciones,
                proveedor, transaccion, reloj, eventos, Duration.ofSeconds(segundos));
    }

    @Bean
    TransferenciasInterbancarias transferenciasInterbancarias(LedgerRepository ledger, TransferenciaRepository transferencias,
                                                              IdempotenciaRepository idempotencia,
                                                              AcumuladoDiarioRepository acumulados, LimiteRepository limites,
                                                              CuentaGateway cuentas, InterbancariaRepository saga,
                                                              EjecutorTransaccional transaccion, Reloj reloj,
                                                              RegistroDeEventos eventos,
                                                              @Value("${fincore.interbancarias.plazo-minutos:10}") long minutos) {
        return new TransferenciasInterbancarias(ledger, transferencias, idempotencia, acumulados, limites, cuentas, saga,
                transaccion, reloj, eventos, Duration.ofMinutes(minutos));
    }

    @Bean
    AvanceDeInterbancarias avanceDeInterbancarias(LedgerRepository ledger, TransferenciaRepository transferencias,
                                                  AcumuladoDiarioRepository acumulados, InterbancariaRepository saga,
                                                  CamaraInterbancaria camara, EjecutorTransaccional transaccion, Reloj reloj,
                                                  RegistroDeEventos eventos,
                                                  @Value("${fincore.interbancarias.lote:20}") int lote,
                                                  @Value("${fincore.interbancarias.max-intentos:20}") int maxIntentos) {
        return new AvanceDeInterbancarias(ledger, transferencias, acumulados, saga, camara, transaccion, reloj, eventos,
                lote, maxIntentos);
    }

    @Bean
    ConciliacionDeInterbancarias conciliacionDeInterbancarias(InterbancariaRepository saga, CamaraInterbancaria camara) {
        return new ConciliacionDeInterbancarias(saga, camara);
    }
}
