package pe.fincore.transaction_service.infrastructure.persistence;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import pe.fincore.transaction_service.domain.model.Cotizacion;
import pe.fincore.transaction_service.domain.model.Dinero;
import pe.fincore.transaction_service.domain.model.Moneda;
import pe.fincore.transaction_service.domain.ports.CotizacionRepository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

@Component
public class CotizacionJdbcAdapter implements CotizacionRepository {

    private static final String SELECCION = "SELECT id, usuario_id, moneda_origen, monto_origen, moneda_destino, "
            + "monto_destino, tasa, expira_en, transferencia_id FROM cotizaciones WHERE id = :id";

    private final JdbcClient jdbc;

    public CotizacionJdbcAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void guardar(Cotizacion c) {
        jdbc.sql("INSERT INTO cotizaciones (id, usuario_id, moneda_origen, monto_origen, moneda_destino, monto_destino, "
                        + "tasa, expira_en) VALUES (:id, :usuario, :monedaOrigen, :montoOrigen, :monedaDestino, "
                        + ":montoDestino, :tasa, :expira)")
                .param("id", c.id())
                .param("usuario", c.usuarioId())
                .param("monedaOrigen", c.origen().moneda().name())
                .param("montoOrigen", c.origen().monto())
                .param("monedaDestino", c.destino().moneda().name())
                .param("montoDestino", c.destino().monto())
                .param("tasa", c.tasa())
                .param("expira", OffsetDateTime.ofInstant(c.expiraEn(), ZoneOffset.UTC))
                .update();
    }

    @Override
    public Optional<Cotizacion> buscar(UUID id) {
        return jdbc.sql(SELECCION).param("id", id).query(CotizacionJdbcAdapter::mapear).optional();
    }

    @Override
    public Optional<Cotizacion> bloquear(UUID id) {
        return jdbc.sql(SELECCION + " FOR UPDATE").param("id", id).query(CotizacionJdbcAdapter::mapear).optional();
    }

    @Override
    public void marcarUsada(UUID cotizacionId, UUID transferenciaId) {
        jdbc.sql("UPDATE cotizaciones SET transferencia_id = :transferencia WHERE id = :id")
                .param("transferencia", transferenciaId)
                .param("id", cotizacionId)
                .update();
    }

    private static Cotizacion mapear(ResultSet rs, int fila) throws SQLException {
        Moneda monedaOrigen = Moneda.valueOf(rs.getString("moneda_origen"));
        Moneda monedaDestino = Moneda.valueOf(rs.getString("moneda_destino"));
        return new Cotizacion(rs.getObject("id", UUID.class), rs.getObject("usuario_id", UUID.class),
                new Dinero(rs.getBigDecimal("monto_origen"), monedaOrigen),
                new Dinero(rs.getBigDecimal("monto_destino"), monedaDestino), rs.getBigDecimal("tasa"),
                rs.getObject("expira_en", OffsetDateTime.class).toInstant(),
                rs.getObject("transferencia_id", UUID.class));
    }
}
