package pe.fincore.transaction_service.infrastructure.outbox;

/** A quién se le entregan los avisos (auditoría, notificaciones...). */
public interface DestinoDeEventos {

    String nombre();

    /** Entrega el aviso. Debe lanzar una excepción si no se pudo entregar. */
    void entregar(String json);
}
