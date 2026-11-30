package pe.fincore.transaction_service.domain.model;

import java.util.Set;

public enum EstadoTransferencia {
    PENDIENTE,
    EN_PROCESO,
    COMPLETADA,
    RECHAZADA,
    FALLIDA,
    REVERSADA;

    public Set<EstadoTransferencia> destinosPermitidos() {
        return switch (this) {
            case PENDIENTE -> Set.of(EN_PROCESO, COMPLETADA, RECHAZADA, FALLIDA);
            case EN_PROCESO -> Set.of(COMPLETADA, REVERSADA);
            case COMPLETADA, RECHAZADA, FALLIDA, REVERSADA -> Set.of();
        };
    }

    public boolean puedePasarA(EstadoTransferencia destino) {
        return destinosPermitidos().contains(destino);
    }

    public boolean esFinal() {
        return destinosPermitidos().isEmpty();
    }
}
