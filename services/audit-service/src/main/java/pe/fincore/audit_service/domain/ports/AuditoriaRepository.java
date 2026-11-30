package pe.fincore.audit_service.domain.ports;

import pe.fincore.audit_service.domain.model.RegistroDeAuditoria;

import java.util.List;
import java.util.UUID;

public interface AuditoriaRepository {

    /** Devuelve false si ese evento ya estaba registrado (un aviso repetido). */
    boolean registrar(RegistroDeAuditoria registro);

    List<RegistroDeAuditoria> consultar(UUID actorId, UUID cuentaId, UUID transferenciaId, int limite);
}
