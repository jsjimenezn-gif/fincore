package pe.fincore.transaction_service.infrastructure.persistence;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import pe.fincore.transaction_service.domain.model.AsientoContable;
import pe.fincore.transaction_service.domain.model.Dinero;
import pe.fincore.transaction_service.domain.model.EstadoTransferencia;
import pe.fincore.transaction_service.domain.model.Moneda;
import pe.fincore.transaction_service.domain.model.Movimiento;
import pe.fincore.transaction_service.domain.model.TipoAsiento;
import pe.fincore.transaction_service.domain.model.TipoOperacion;
import pe.fincore.transaction_service.domain.model.Transferencia;
import pe.fincore.transaction_service.domain.ports.TransferenciaRepository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Component
public class TransferenciaJdbcAdapter implements TransferenciaRepository {

    private final JdbcClient jdbc;

    public TransferenciaJdbcAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<Transferencia> buscarPorId(UUID id) {
        return jdbc.sql("SELECT id, usuario_id, tipo, cuenta_origen_id, cuenta_destino_id, monto_origen, moneda_origen, "
                        + "estado, motivo, version FROM transferencias WHERE id = :id")
                .param("id", id)
                .query(TransferenciaJdbcAdapter::mapear)
                .optional();
    }

    @Override
    public void guardar(Transferencia t) {
        if (t.version() == null) {
            jdbc.sql("INSERT INTO transferencias (id, usuario_id, tipo, cuenta_origen_id, cuenta_destino_id, "
                            + "monto_origen, moneda_origen, estado, motivo) "
                            + "VALUES (:id, :usuario, :tipo, :origen, :destino, :monto, :moneda, :estado, :motivo)")
                    .param("id", t.id())
                    .param("usuario", t.usuarioId())
                    .param("tipo", t.tipo().name())
                    .param("origen", t.cuentaOrigenId())
                    .param("destino", t.cuentaDestinoId())
                    .param("monto", t.monto().monto())
                    .param("moneda", t.monto().moneda().name())
                    .param("estado", t.estado().name())
                    .param("motivo", t.motivo(), Types.VARCHAR)
                    .update();
            t.asignarVersion(0L);
        } else {
            int filas = jdbc.sql("UPDATE transferencias SET estado = :estado, motivo = :motivo, "
                            + "actualizada_en = now(), version = version + 1 WHERE id = :id AND version = :version")
                    .param("estado", t.estado().name())
                    .param("motivo", t.motivo(), Types.VARCHAR)
                    .param("id", t.id())
                    .param("version", t.version())
                    .update();
            if (filas == 0) {
                throw new IllegalStateException("La operación fue modificada por otro proceso");
            }
            t.asignarVersion(t.version() + 1);
        }
    }

    @Override
    public void registrarAsientos(UUID transferenciaId, List<AsientoContable> asientos) {
        for (AsientoContable asiento : asientos) {
            jdbc.sql("INSERT INTO asientos (transferencia_id, cuenta_id, tipo, monto, moneda) "
                            + "VALUES (:transferencia, :cuenta, :tipo, :monto, :moneda)")
                    .param("transferencia", transferenciaId)
                    .param("cuenta", asiento.cuentaId())
                    .param("tipo", asiento.tipo().name())
                    .param("monto", asiento.monto().monto())
                    .param("moneda", asiento.monto().moneda().name())
                    .update();
        }
    }

    @Override
    public List<Movimiento> movimientos(UUID cuentaId, Long antesDeId, int limite) {
        String sql = "SELECT id, transferencia_id, tipo, monto, moneda, creado_en FROM asientos WHERE cuenta_id = :cuenta "
                + (antesDeId != null ? "AND id < :antes " : "")
                + "ORDER BY id DESC LIMIT :limite";
        JdbcClient.StatementSpec consulta = jdbc.sql(sql).param("cuenta", cuentaId);
        if (antesDeId != null) {
            consulta = consulta.param("antes", antesDeId);
        }
        return consulta.param("limite", limite).query(TransferenciaJdbcAdapter::mapearMovimiento).list();
    }

    private static Transferencia mapear(ResultSet rs, int fila) throws SQLException {
        Moneda moneda = Moneda.valueOf(rs.getString("moneda_origen"));
        return Transferencia.reconstituir(
                rs.getObject("id", UUID.class), rs.getObject("usuario_id", UUID.class),
                TipoOperacion.valueOf(rs.getString("tipo")),
                rs.getObject("cuenta_origen_id", UUID.class), rs.getObject("cuenta_destino_id", UUID.class),
                new Dinero(rs.getBigDecimal("monto_origen"), moneda),
                EstadoTransferencia.valueOf(rs.getString("estado")), rs.getString("motivo"), rs.getLong("version"));
    }

    private static Movimiento mapearMovimiento(ResultSet rs, int fila) throws SQLException {
        Moneda moneda = Moneda.valueOf(rs.getString("moneda"));
        return new Movimiento(rs.getLong("id"), rs.getObject("transferencia_id", UUID.class),
                TipoAsiento.valueOf(rs.getString("tipo")), new Dinero(rs.getBigDecimal("monto"), moneda),
                rs.getObject("creado_en", OffsetDateTime.class).toInstant());
    }
}
