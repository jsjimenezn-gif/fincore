package pe.fincore.transaction_service.infrastructure.persistence;

import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import pe.fincore.transaction_service.domain.ports.EjecutorTransaccional;

import java.util.function.Supplier;

@Component
public class EjecutorTransaccionalSpring implements EjecutorTransaccional {

    private final TransactionTemplate plantilla;

    public EjecutorTransaccionalSpring(PlatformTransactionManager gestor) {
        this.plantilla = new TransactionTemplate(gestor);
    }

    @Override
    public <T> T ejecutar(Supplier<T> operacion) {
        return plantilla.execute(estado -> operacion.get());
    }
}
