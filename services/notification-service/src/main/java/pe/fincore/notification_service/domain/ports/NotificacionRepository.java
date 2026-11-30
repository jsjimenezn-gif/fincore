package pe.fincore.notification_service.domain.ports;

import pe.fincore.notification_service.domain.model.Notificacion;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface NotificacionRepository {

    /**
     * Reserva la notificación. Devuelve su identificador si es nueva O si quedó pendiente de un intento anterior
     * que falló; devuelve vacío si ya fue enviada (un aviso repetido).
     */
    Optional<Long> reservar(Notificacion notificacion);

    void marcarEnviada(long id);

    List<NotificacionGuardada> delCliente(UUID clienteId, int limite);
}
