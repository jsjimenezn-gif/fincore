package pe.fincore.transaction_service.infrastructure.outbox;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Pone a trabajar al cartero cada pocos segundos. Se puede apagar con fincore.outbox.habilitado=false. */
@Component
@ConditionalOnProperty(name = "fincore.outbox.habilitado", havingValue = "true", matchIfMissing = true)
public class PlanificadorDeOutbox {

    private static final Logger LOG = LoggerFactory.getLogger(PlanificadorDeOutbox.class);

    private final PublicadorDeOutbox publicador;

    public PlanificadorDeOutbox(PublicadorDeOutbox publicador) {
        this.publicador = publicador;
    }

    @Scheduled(fixedDelayString = "${fincore.outbox.intervalo-ms:2000}")
    void ejecutar() {
        try {
            publicador.publicarPendientes();
        } catch (RuntimeException e) {
            LOG.warn("El cartero del Outbox tuvo un problema y reintentará: {}", e.getMessage());
        }
    }
}
