package pe.fincore.notification_service.infrastructure.persistence;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import pe.fincore.notification_service.domain.model.Notificacion;
import pe.fincore.notification_service.domain.ports.NotificacionGuardada;
import pe.fincore.notification_service.domain.ports.NotificacionRepository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Component
public class NotificacionJdbcAdapter implements NotificacionRepository {

    static final String CANAL = "EMAIL_SIMULADO";

    private final JdbcClient jdbc;

    public NotificacionJdbcAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<Long> reservar(Notificacion n) {
        // Si ya existe y quedó PENDIENTE (un envío anterior falló), se reintenta; si ya fue ENVIADA, no devuelve nada.
        return jdbc.sql("INSERT INTO notificaciones (evento_id, cliente_id, plantilla, canal, asunto, mensaje, estado) "
                        + "VALUES (:evento, :cliente, :plantilla, :canal, :asunto, :mensaje, 'PENDIENTE') "
                        + "ON CONFLICT (evento_id, cliente_id, plantilla) "
                        + "DO UPDATE SET intentos = notificaciones.intentos + 1 WHERE notificaciones.estado = 'PENDIENTE' "
                        + "RETURNING id")
                .param("evento", n.eventoId())
                .param("cliente", n.clienteId())
                .param("plantilla", n.plantilla())
                .param("canal", CANAL)
                .param("asunto", n.asunto())
                .param("mensaje", n.mensaje())
                .query(Long.class)
                .optional();
    }

    @Override
    public void marcarEnviada(long id) {
        jdbc.sql("UPDATE notificaciones SET estado = 'ENVIADA' WHERE id = :id").param("id", id).update();
    }

    @Override
    public List<NotificacionGuardada> delCliente(UUID clienteId, int limite) {
        return jdbc.sql("SELECT id, plantilla, canal, asunto, mensaje, estado, creada_en FROM notificaciones "
                        + "WHERE cliente_id = :cliente ORDER BY id DESC LIMIT :limite")
                .param("cliente", clienteId)
                .param("limite", limite)
                .query((rs, fila) -> new NotificacionGuardada(rs.getLong("id"), rs.getString("plantilla"),
                        rs.getString("canal"), rs.getString("asunto"), rs.getString("mensaje"), rs.getString("estado"),
                        rs.getObject("creada_en", OffsetDateTime.class).toInstant()))
                .list();
    }
}
