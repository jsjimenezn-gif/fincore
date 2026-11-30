package pe.fincore.transaction_service.infrastructure.outbox;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import pe.fincore.transaction_service.domain.model.EventoDeOperacion;
import pe.fincore.transaction_service.domain.ports.RegistroDeEventos;

import java.util.List;
import java.util.UUID;

@Component
public class OutboxJdbcAdapter implements RegistroDeEventos {

    private static final int MAX_ERROR = 300;

    private final JdbcClient jdbc;

    public OutboxJdbcAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void registrar(EventoDeOperacion evento) {
        jdbc.sql("INSERT INTO outbox (id, tipo_evento, payload) VALUES (:id, :tipo, CAST(:payload AS jsonb))")
                .param("id", evento.eventoId())
                .param("tipo", evento.tipoEvento())
                .param("payload", EventoJson.de(evento))
                .update();
    }

    /**
     * Toma un lote de avisos pendientes y los «alquila» 30 segundos: así dos copias del cartero no
     * reparten el mismo aviso a la vez, y no se mantiene ningún bloqueo mientras se espera la red.
     */
    public List<EventoPendiente> reclamar(int lote) {
        return jdbc.sql("UPDATE outbox SET siguiente_intento_en = now() + interval '30 seconds' "
                        + "WHERE id IN (SELECT id FROM outbox WHERE estado = 'PENDIENTE' AND siguiente_intento_en <= now() "
                        + "ORDER BY creado_en LIMIT :lote FOR UPDATE SKIP LOCKED) "
                        + "RETURNING id, CAST(payload AS text) AS payload, intentos")
                .param("lote", lote)
                .query((rs, fila) -> new EventoPendiente(rs.getObject("id", UUID.class), rs.getString("payload"),
                        rs.getInt("intentos")))
                .list();
    }

    public void marcarPublicado(UUID id) {
        jdbc.sql("UPDATE outbox SET estado = 'PUBLICADO', publicado_en = now(), ultimo_error = NULL WHERE id = :id")
                .param("id", id)
                .update();
    }

    /** Anota el fallo y programa el próximo intento (2, 4, 8... hasta 60 segundos). Tras el máximo, queda «MUERTO». */
    public void marcarFallo(UUID id, int intentosPrevios, String error, int maxIntentos) {
        int intentos = intentosPrevios + 1;
        String estado = intentos >= maxIntentos ? "MUERTO" : "PENDIENTE";
        long esperaSegundos = Math.min(60L, 1L << Math.min(intentos, 6));
        String mensaje = error == null ? "error desconocido" : error.substring(0, Math.min(error.length(), MAX_ERROR));
        jdbc.sql("UPDATE outbox SET intentos = :intentos, estado = :estado, ultimo_error = :error, "
                        + "siguiente_intento_en = now() + (CAST(:espera AS double precision) * interval '1 second') "
                        + "WHERE id = :id")
                .param("intentos", intentos)
                .param("estado", estado)
                .param("error", mensaje)
                .param("espera", esperaSegundos)
                .param("id", id)
                .update();
    }
}
