package pe.fincore.interbank_service.infrastructure.persistence;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import pe.fincore.interbank_service.domain.model.Envio;
import pe.fincore.interbank_service.domain.model.EstadoDeEnvio;
import pe.fincore.interbank_service.domain.ports.EnvioRepository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Component
public class EnvioJdbcAdapter implements EnvioRepository {

    private static final String SELECCION = "SELECT referencia, cci_destino, monto, moneda, estado, motivo, recibido_en, "
            + "resuelto_en FROM envios";

    private final JdbcClient jdbc;

    public EnvioJdbcAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean insertarSiNoExiste(Envio e) {
        int filas = jdbc.sql("INSERT INTO envios (referencia, cci_destino, monto, moneda, estado, recibido_en) "
                        + "VALUES (:ref, :cci, :monto, :moneda, 'PENDIENTE', :recibido) ON CONFLICT (referencia) DO NOTHING")
                .param("ref", e.referencia())
                .param("cci", e.cciDestino())
                .param("monto", e.monto())
                .param("moneda", e.moneda())
                .param("recibido", OffsetDateTime.ofInstant(e.recibidoEn(), ZoneOffset.UTC))
                .update();
        return filas == 1;
    }

    @Override
    public Optional<Envio> buscar(UUID referencia) {
        return jdbc.sql(SELECCION + " WHERE referencia = :ref").param("ref", referencia)
                .query(EnvioJdbcAdapter::mapear).optional();
    }

    @Override
    public boolean resolver(UUID referencia, EstadoDeEnvio estado, String motivo, Instant ahora) {
        int filas = jdbc.sql("UPDATE envios SET estado = :estado, motivo = :motivo, resuelto_en = :ahora "
                        + "WHERE referencia = :ref AND estado = 'PENDIENTE'")
                .param("estado", estado.name())
                .param("motivo", motivo, Types.VARCHAR)
                .param("ahora", OffsetDateTime.ofInstant(ahora, ZoneOffset.UTC))
                .param("ref", referencia)
                .update();
        return filas == 1;
    }

    @Override
    public List<Envio> delDia(LocalDate fecha) {
        return jdbc.sql(SELECCION + " WHERE CAST(recibido_en AT TIME ZONE 'America/Lima' AS date) = :fecha ORDER BY recibido_en")
                .param("fecha", fecha)
                .query(EnvioJdbcAdapter::mapear)
                .list();
    }

    private static Envio mapear(ResultSet rs, int fila) throws SQLException {
        OffsetDateTime resuelto = rs.getObject("resuelto_en", OffsetDateTime.class);
        return new Envio(rs.getObject("referencia", UUID.class), rs.getString("cci_destino"), rs.getBigDecimal("monto"),
                rs.getString("moneda"), EstadoDeEnvio.valueOf(rs.getString("estado")), rs.getString("motivo"),
                rs.getObject("recibido_en", OffsetDateTime.class).toInstant(), resuelto == null ? null : resuelto.toInstant());
    }
}
