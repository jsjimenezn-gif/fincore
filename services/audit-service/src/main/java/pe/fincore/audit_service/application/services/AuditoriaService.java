package pe.fincore.audit_service.application.services;

import pe.fincore.audit_service.domain.model.RegistroDeAuditoria;
import pe.fincore.audit_service.domain.ports.AuditoriaRepository;

import java.util.List;
import java.util.UUID;

public class AuditoriaService {

    private static final int MAX_REGISTROS = 200;

    private final AuditoriaRepository registros;

    public AuditoriaService(AuditoriaRepository registros) {
        this.registros = registros;
    }

    public boolean registrar(RegistroDeAuditoria registro) {
        return registros.registrar(registro);
    }

    public List<RegistroDeAuditoria> consultar(UUID actorId, UUID cuentaId, UUID transferenciaId, int limite) {
        int limiteSeguro = Math.min(Math.max(limite, 1), MAX_REGISTROS);
        return registros.consultar(actorId, cuentaId, transferenciaId, limiteSeguro);
    }
}
