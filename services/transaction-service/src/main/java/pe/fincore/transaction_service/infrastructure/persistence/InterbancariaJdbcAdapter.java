package pe.fincore.transaction_service.infrastructure.persistence;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import pe.fincore.transaction_service.domain.model.Dinero;
import pe.fincore.transaction_service.domain.model.EstadoTransferencia;
import pe.fincore.transaction_service.domain.model.Moneda;
import pe.fincore.transaction_service.domain.model.RegistroLocal;
import pe.fincore.transaction_service.domain.ports.InterbancariaPendiente;
import pe.fincore.transaction_service.domain.ports.InterbancariaRepository;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

@Component
public class InterbancariaJdbcAdapter implements InterbancariaRepository {

    private static final int MAX_ERROR = 300;

    private final JdbcClient jdbc;

    public InterbancariaJdbcAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void crear(UUID transferenciaId, UUID clienteOrigenId, String cciDestino, LocalDate fechaSolicitud, Instant venceEn) {
        jdbc.sql("INSERT INTO interbancarias (transferencia_id, cliente_origen_id, cci_destino, fecha_solicitud, vence_en) "
                        + "VALUES (:id, :cliente, :cci, :fecha, :vence)")
                .param("id", transferenciaId)
                .param("cliente", clienteOrigenId)
                .param("cci", cciDestino)
                .param("fecha", fechaSolicitud)
                .param("vence", OffsetDateTime.ofInstant(venceEn, ZoneOffset.UTC))
                .update();
    }

    @Override
    public List<InterbancariaPendiente> reclamar(int lote) {
        return jdbc.sql("UPDATE interbancarias SET proximo_intento_en = now() + interval '30 seconds' "
                        + "WHERE transferencia_id IN (SELECT transferencia_id FROM interbancarias "
                        + "WHERE NOT resuelta AND NOT en_revision AND proximo_intento_en <= now() "
                        + "ORDER BY proximo_intento_en LIMIT :lote FOR UPDATE SKIP LOCKED) "
                        + "RETURNING transferencia_id, cliente_origen_id, cci_destino, fecha_solicitud, vence_en, "
                        + "(enviada_en IS NOT NULL) AS enviada, intentos")
                .param("lote", lote)
                .query((rs, fila) -> new InterbancariaPendiente(rs.getObject("transferencia_id", UUID.class),
                        rs.getObject("cliente_origen_id", UUID.class), rs.getString("cci_destino"),
                        rs.getObject("fecha_solicitud", LocalDate.class),
                        rs.getObject("vence_en", OffsetDateTime.class).toInstant(), rs.getBoolean("enviada"),
                        rs.getInt("intentos")))
                .list();
    }

    @Override
    public void marcarEnviada(UUID transferenciaId) {
        jdbc.sql("UPDATE interbancarias SET enviada_en = now(), proximo_intento_en = now(), intentos = 0, "
                        + "ultimo_error = NULL WHERE transferencia_id = :id")
                .param("id", transferenciaId)
                .update();
    }

    @Override
    public void reprogramar(UUID transferenciaId, int segundos) {
        jdbc.sql("UPDATE interbancarias SET proximo_intento_en = now() + (CAST(:segundos AS double precision) * interval '1 second') "
                        + "WHERE transferencia_id = :id")
                .param("segundos", segundos)
                .param("id", transferenciaId)
                .update();
    }

    @Override
    public void marcarResuelta(UUID transferenciaId) {
        jdbc.sql("UPDATE interbancarias SET resuelta = TRUE, resuelta_en = now() WHERE transferencia_id = :id")
                .param("id", transferenciaId)
                .update();
    }

    @Override
    public void registrarFallo(UUID transferenciaId, int intentosPrevios, String error, int maxIntentos) {
        int intentos = intentosPrevios + 1;
        boolean enRevision = intentos >= maxIntentos;
        long espera = Math.min(60L, 1L << Math.min(intentos, 6));
        String mensaje = error == null ? "error desconocido" : error.substring(0, Math.min(error.length(), MAX_ERROR));
        jdbc.sql("UPDATE interbancarias SET intentos = :intentos, ultimo_error = :error, en_revision = :revision, "
                        + "proximo_intento_en = now() + (CAST(:espera AS double precision) * interval '1 second') "
                        + "WHERE transferencia_id = :id")
                .param("intentos", intentos)
                .param("error", mensaje)
                .param("revision", enRevision)
                .param("espera", espera)
                .param("id", transferenciaId)
                .update();
    }

    @Override
    public void ponerEnRevision(UUID transferenciaId, String motivo) {
        jdbc.sql("UPDATE interbancarias SET en_revision = TRUE, ultimo_error = :motivo WHERE transferencia_id = :id")
                .param("motivo", motivo)
                .param("id", transferenciaId)
                .update();
    }

    @Override
    public List<RegistroLocal> delDia(LocalDate fecha) {
        return jdbc.sql("SELECT t.id, t.estado, t.monto_origen, t.moneda_origen FROM interbancarias i "
                        + "JOIN transferencias t ON t.id = i.transferencia_id WHERE i.fecha_solicitud = :fecha ORDER BY t.creada_en")
                .param("fecha", fecha)
                .query((rs, fila) -> new RegistroLocal(rs.getObject("id", UUID.class),
                        EstadoTransferencia.valueOf(rs.getString("estado")),
                        new Dinero(rs.getBigDecimal("monto_origen"), Moneda.valueOf(rs.getString("moneda_origen")))))
                .list();
    }
}
