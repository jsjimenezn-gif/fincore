package pe.fincore.transaction_service.infrastructure.persistence;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import pe.fincore.transaction_service.domain.model.ClaveIdempotencia;
import pe.fincore.transaction_service.domain.ports.IdempotenciaRepository;
import pe.fincore.transaction_service.domain.ports.RegistroIdempotencia;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

@Component
public class IdempotenciaJdbcAdapter implements IdempotenciaRepository {

    private final JdbcClient jdbc;

    public IdempotenciaJdbcAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<RegistroIdempotencia> buscar(UUID usuarioId, ClaveIdempotencia clave) {
        return jdbc.sql("SELECT huella, transferencia_id FROM claves_idempotencia "
                        + "WHERE usuario_id = :usuario AND clave = :clave AND expira_en > now()")
                .param("usuario", usuarioId)
                .param("clave", clave.valor())
                .query((rs, fila) -> new RegistroIdempotencia(rs.getString("huella"),
                        rs.getObject("transferencia_id", UUID.class)))
                .optional();
    }

    @Override
    public boolean reservar(UUID usuarioId, ClaveIdempotencia clave, String huella, Instant expiraEn) {
        // Una clave vencida deja de contar: se limpia para poder reutilizar ese identificador.
        jdbc.sql("DELETE FROM claves_idempotencia WHERE usuario_id = :usuario AND clave = :clave AND expira_en <= now()")
                .param("usuario", usuarioId)
                .param("clave", clave.valor())
                .update();
        // Si dos intentos iguales llegan a la vez, el segundo ESPERA aquí hasta que el primero termine.
        int filas = jdbc.sql("INSERT INTO claves_idempotencia (usuario_id, clave, huella, expira_en) "
                        + "VALUES (:usuario, :clave, :huella, :expira) ON CONFLICT (usuario_id, clave) DO NOTHING")
                .param("usuario", usuarioId)
                .param("clave", clave.valor())
                .param("huella", huella)
                .param("expira", OffsetDateTime.ofInstant(expiraEn, ZoneOffset.UTC))
                .update();
        return filas == 1;
    }

    @Override
    public void vincular(UUID usuarioId, ClaveIdempotencia clave, UUID transferenciaId) {
        jdbc.sql("UPDATE claves_idempotencia SET transferencia_id = :transferencia "
                        + "WHERE usuario_id = :usuario AND clave = :clave")
                .param("transferencia", transferenciaId)
                .param("usuario", usuarioId)
                .param("clave", clave.valor())
                .update();
    }
}
