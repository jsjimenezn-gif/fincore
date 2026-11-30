package pe.fincore.transaction_service.domain.ports;

import pe.fincore.transaction_service.domain.model.RegistroLocal;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** El estado de la saga de cada transferencia a otro banco. */
public interface InterbancariaRepository {

    void crear(UUID transferenciaId, UUID clienteOrigenId, String cciDestino, LocalDate fechaSolicitud, Instant venceEn);

    /** Toma un lote de pendientes y los «alquila» 30 segundos, para que dos procesos no atiendan la misma. */
    List<InterbancariaPendiente> reclamar(int lote);

    void marcarEnviada(UUID transferenciaId);

    void reprogramar(UUID transferenciaId, int segundos);

    void marcarResuelta(UUID transferenciaId);

    void registrarFallo(UUID transferenciaId, int intentosPrevios, String error, int maxIntentos);

    void ponerEnRevision(UUID transferenciaId, String motivo);

    List<RegistroLocal> delDia(LocalDate fecha);
}
