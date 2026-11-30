package pe.fincore.transaction_service.infrastructure.outbox;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import pe.fincore.transaction_service.application.services.AvanceDeInterbancarias;

/** Pone a trabajar la saga de las transferencias a otros bancos. Se apaga con fincore.interbancarias.habilitado=false. */
@Component
@ConditionalOnProperty(name = "fincore.interbancarias.habilitado", havingValue = "true", matchIfMissing = true)
public class PlanificadorDeInterbancarias {

    private static final Logger LOG = LoggerFactory.getLogger(PlanificadorDeInterbancarias.class);

    private final AvanceDeInterbancarias avance;

    public PlanificadorDeInterbancarias(AvanceDeInterbancarias avance) {
        this.avance = avance;
    }

    @Scheduled(fixedDelayString = "${fincore.interbancarias.intervalo-ms:2000}")
    void ejecutar() {
        try {
            avance.procesarPendientes();
        } catch (RuntimeException e) {
            LOG.warn("La saga de transferencias interbancarias tuvo un problema y reintentará: {}", e.getMessage());
        }
    }
}
