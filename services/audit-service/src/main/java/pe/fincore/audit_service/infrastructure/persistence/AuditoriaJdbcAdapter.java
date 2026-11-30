package pe.fincore.audit_service.infrastructure.persistence;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import pe.fincore.audit_service.domain.model.RegistroDeAuditoria;
import pe.fincore.audit_service.domain.ports.AuditoriaRepository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

@Component
public class AuditoriaJdbcAdapter implements AuditoriaRepository {

    private final JdbcClient jdbc;

    public AuditoriaJdbcAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean registrar(RegistroDeAuditoria r) {
        int filas = jdbc.sql("INSERT INTO registros_auditoria (evento_id, tipo_evento, actor_id, transferencia_id, "
                        + "tipo_operacion, cuenta_origen_id, cuenta_destino_id, monto, moneda, resultado, motivo, ocurrido_en) "
                        + "VALUES (:evento, :tipo, :actor, :transferencia, :operacion, :origen, :destino, :monto, :moneda, "
                        + ":resultado, :motivo, :ocurrido) ON CONFLICT (evento_id) DO NOTHING")
                .param("evento", r.eventoId())
                .param("tipo", r.tipoEvento())
                .param("actor", r.actorId())
                .param("transferencia", r.transferenciaId(), Types.OTHER)
                .param("operacion", r.tipoOperacion(), Types.VARCHAR)
                .param("origen", r.cuentaOrigenId(), Types.OTHER)
                .param("destino", r.cuentaDestinoId(), Types.OTHER)
                .param("monto", r.monto(), Types.NUMERIC)
                .param("moneda", r.moneda(), Types.VARCHAR)
                .param("resultado", r.resultado())
                .param("motivo", r.motivo(), Types.VARCHAR)
                .param("ocurrido", OffsetDateTime.ofInstant(r.ocurridoEn(), ZoneOffset.UTC))
                .update();
        return filas == 1;
    }

    @Override
    public List<RegistroDeAuditoria> consultar(UUID actorId, UUID cuentaId, UUID transferenciaId, int limite) {
        StringBuilder sql = new StringBuilder("SELECT evento_id, tipo_evento, actor_id, transferencia_id, tipo_operacion, "
                + "cuenta_origen_id, cuenta_destino_id, monto, moneda, resultado, motivo, ocurrido_en "
                + "FROM registros_auditoria WHERE 1 = 1");
        if (actorId != null) {
            sql.append(" AND actor_id = :actor");
        }
        if (cuentaId != null) {
            sql.append(" AND (cuenta_origen_id = :cuenta OR cuenta_destino_id = :cuenta)");
        }
        if (transferenciaId != null) {
            sql.append(" AND transferencia_id = :transferencia");
        }
        sql.append(" ORDER BY ocurrido_en DESC, id DESC LIMIT :limite");
        JdbcClient.StatementSpec consulta = jdbc.sql(sql.toString());
        if (actorId != null) {
            consulta = consulta.param("actor", actorId);
        }
        if (cuentaId != null) {
            consulta = consulta.param("cuenta", cuentaId);
        }
        if (transferenciaId != null) {
            consulta = consulta.param("transferencia", transferenciaId);
        }
        return consulta.param("limite", limite).query(AuditoriaJdbcAdapter::mapear).list();
    }

    private static RegistroDeAuditoria mapear(ResultSet rs, int fila) throws SQLException {
        return new RegistroDeAuditoria(rs.getObject("evento_id", UUID.class), rs.getString("tipo_evento"),
                rs.getObject("actor_id", UUID.class), rs.getObject("transferencia_id", UUID.class),
                rs.getString("tipo_operacion"), rs.getObject("cuenta_origen_id", UUID.class),
                rs.getObject("cuenta_destino_id", UUID.class), rs.getBigDecimal("monto"), rs.getString("moneda"),
                rs.getString("resultado"), rs.getString("motivo"),
                rs.getObject("ocurrido_en", OffsetDateTime.class).toInstant());
    }
}
