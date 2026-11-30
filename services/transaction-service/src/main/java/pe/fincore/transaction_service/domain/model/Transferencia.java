package pe.fincore.transaction_service.domain.model;

import java.util.UUID;

/** Una operación de dinero y su estado. Los estados finales son definitivos: una corrección es una operación nueva. */
public class Transferencia {

    private static final int MAX_MOTIVO = 200;

    private final UUID id;
    private final UUID usuarioId;
    private final TipoOperacion tipo;
    private final UUID cuentaOrigenId;
    private final UUID cuentaDestinoId;
    private final Dinero monto;
    private EstadoTransferencia estado;
    private String motivo;
    private Long version;

    private Transferencia(UUID id, UUID usuarioId, TipoOperacion tipo, UUID cuentaOrigenId, UUID cuentaDestinoId,
                          Dinero monto, EstadoTransferencia estado, String motivo, Long version) {
        this.id = id;
        this.usuarioId = usuarioId;
        this.tipo = tipo;
        this.cuentaOrigenId = cuentaOrigenId;
        this.cuentaDestinoId = cuentaDestinoId;
        this.monto = monto;
        this.estado = estado;
        this.motivo = motivo;
        this.version = version;
    }

    /** Inicia una operación NUEVA: queda pendiente. */
    public static Transferencia iniciar(UUID usuarioId, TipoOperacion tipo, UUID cuentaOrigenId,
                                        UUID cuentaDestinoId, Dinero monto) {
        validar(usuarioId, tipo, cuentaOrigenId, cuentaDestinoId, monto);
        return new Transferencia(UUID.randomUUID(), usuarioId, tipo, cuentaOrigenId, cuentaDestinoId, monto,
                EstadoTransferencia.PENDIENTE, null, null);
    }

    /** Reconstruye una operación que YA existía (por ejemplo, leída de la base de datos). */
    public static Transferencia reconstituir(UUID id, UUID usuarioId, TipoOperacion tipo, UUID cuentaOrigenId,
                                             UUID cuentaDestinoId, Dinero monto, EstadoTransferencia estado,
                                             String motivo, Long version) {
        if (id == null || estado == null) {
            throw new IllegalArgumentException("El id y el estado son obligatorios");
        }
        validar(usuarioId, tipo, cuentaOrigenId, cuentaDestinoId, monto);
        return new Transferencia(id, usuarioId, tipo, cuentaOrigenId, cuentaDestinoId, monto, estado, motivo, version);
    }

    private static void validar(UUID usuarioId, TipoOperacion tipo, UUID origen, UUID destino, Dinero monto) {
        if (usuarioId == null || tipo == null || origen == null || destino == null || monto == null) {
            throw new IllegalArgumentException("El usuario, el tipo, las cuentas y el monto son obligatorios");
        }
        if (origen.equals(destino)) {
            throw new IllegalArgumentException("La cuenta de origen y la de destino deben ser distintas");
        }
        if (!monto.esMayorQueCero()) {
            throw new IllegalArgumentException("El monto debe ser mayor que cero");
        }
    }

    public void completar() {
        pasarA(EstadoTransferencia.COMPLETADA);
    }

    public void iniciarEnvioExterno() {
        pasarA(EstadoTransferencia.EN_PROCESO);
    }

    /** No se movió dinero: se rechazó antes de empezar (fondos, límites, cuenta bloqueada...). */
    public void rechazar(String motivo) {
        // Primero se valida y SOLO si todo está bien se modifica: nunca queda un cambio a medias.
        String motivoLimpio = normalizarMotivo(motivo);
        pasarA(EstadoTransferencia.RECHAZADA);
        this.motivo = motivoLimpio;
    }

    /** Error técnico antes de mover dinero. */
    public void fallar(String motivo) {
        // Primero se valida y SOLO si todo está bien se modifica: nunca queda un cambio a medias.
        String motivoLimpio = normalizarMotivo(motivo);
        pasarA(EstadoTransferencia.FALLIDA);
        this.motivo = motivoLimpio;
    }

    /** El dinero había salido y se devolvió (por ejemplo, la otra entidad rechazó la operación). */
    public void revertir(String motivo) {
        // Primero se valida y SOLO si todo está bien se modifica: nunca queda un cambio a medias.
        String motivoLimpio = normalizarMotivo(motivo);
        pasarA(EstadoTransferencia.REVERSADA);
        this.motivo = motivoLimpio;
    }

    public boolean esFinal() {
        return estado.esFinal();
    }

    public void asignarVersion(Long version) {
        this.version = version;
    }

    private void pasarA(EstadoTransferencia destino) {
        if (!estado.puedePasarA(destino)) {
            throw new TransicionInvalidaException(estado, destino);
        }
        this.estado = destino;
    }

    private static String normalizarMotivo(String motivo) {
        if (motivo == null || motivo.isBlank()) {
            throw new IllegalArgumentException("El motivo es obligatorio");
        }
        String limpio = motivo.trim().replaceAll("\\s+", " ");
        if (limpio.length() > MAX_MOTIVO) {
            throw new IllegalArgumentException("El motivo no puede superar " + MAX_MOTIVO + " caracteres");
        }
        return limpio;
    }

    public UUID id() {
        return id;
    }

    public UUID usuarioId() {
        return usuarioId;
    }

    public TipoOperacion tipo() {
        return tipo;
    }

    public UUID cuentaOrigenId() {
        return cuentaOrigenId;
    }

    public UUID cuentaDestinoId() {
        return cuentaDestinoId;
    }

    public Dinero monto() {
        return monto;
    }

    public EstadoTransferencia estado() {
        return estado;
    }

    public String motivo() {
        return motivo;
    }

    public Long version() {
        return version;
    }
}
