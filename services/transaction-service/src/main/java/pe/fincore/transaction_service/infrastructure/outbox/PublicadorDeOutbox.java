package pe.fincore.transaction_service.infrastructure.outbox;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/**
 * El «cartero»: reparte los avisos pendientes a todos los destinos. Un aviso solo se da por entregado
 * cuando TODOS los destinos lo recibieron. Si uno falla, se reintenta el aviso completo: por eso un destino
 * puede recibirlo dos veces, y por eso los destinos reconocen los avisos repetidos (idempotencia).
 */
public class PublicadorDeOutbox {

    private static final Logger LOG = LoggerFactory.getLogger(PublicadorDeOutbox.class);

    private final OutboxJdbcAdapter outbox;
    private final List<DestinoDeEventos> destinos;
    private final int lote;
    private final int maxIntentos;

    public PublicadorDeOutbox(OutboxJdbcAdapter outbox, List<DestinoDeEventos> destinos, int lote, int maxIntentos) {
        this.outbox = outbox;
        this.destinos = destinos;
        this.lote = lote;
        this.maxIntentos = maxIntentos;
    }

    /** Devuelve cuántos avisos quedaron completamente entregados. */
    public int publicarPendientes() {
        int publicados = 0;
        for (EventoPendiente evento : outbox.reclamar(lote)) {
            try {
                for (DestinoDeEventos destino : destinos) {
                    destino.entregar(evento.payloadJson());
                }
                outbox.marcarPublicado(evento.id());
                publicados++;
            } catch (RuntimeException e) {
                outbox.marcarFallo(evento.id(), evento.intentos(), e.getMessage(), maxIntentos);
                LOG.warn("No se pudo entregar el aviso {} (intento {}): {}", evento.id(), evento.intentos() + 1, e.getMessage());
            }
        }
        return publicados;
    }
}
