package pe.fincore.account_service.domain.model;

import java.util.UUID;

/**
 * Datos y estado de una cuenta. OJO: aquí NO está el saldo. El saldo vive en el libro contable
 * (transaction-service), para que cada transferencia sea una sola operación atómica.
 */
public class Cuenta {

    private static final int MAX_MOTIVO = 200;

    private final UUID id;
    private final UUID clienteId;
    private final TipoCuenta tipo;
    private final Moneda moneda;
    private final NumeroCuenta numero;
    private final Cci cci;
    private EstadoCuenta estado;
    private String motivoBloqueo;
    private Long version;

    private Cuenta(UUID id, UUID clienteId, TipoCuenta tipo, Moneda moneda, NumeroCuenta numero, Cci cci,
                   EstadoCuenta estado, String motivoBloqueo, Long version) {
        this.id = id;
        this.clienteId = clienteId;
        this.tipo = tipo;
        this.moneda = moneda;
        this.numero = numero;
        this.cci = cci;
        this.estado = estado;
        this.motivoBloqueo = motivoBloqueo;
        this.version = version;
    }

    /** Abre una cuenta NUEVA: queda activa y su CCI se genera a partir de su número. */
    public static Cuenta abrir(UUID clienteId, TipoCuenta tipo, Moneda moneda, NumeroCuenta numero) {
        exigir(clienteId, "El cliente es obligatorio");
        exigir(tipo, "El tipo de cuenta es obligatorio");
        exigir(moneda, "La moneda es obligatoria");
        exigir(numero, "El número de cuenta es obligatorio");
        return new Cuenta(UUID.randomUUID(), clienteId, tipo, moneda, numero, Cci.generarPara(numero),
                EstadoCuenta.ACTIVA, null, null);
    }

    /** Reconstruye una cuenta que YA existía (por ejemplo, leída de la base de datos). */
    public static Cuenta reconstituir(UUID id, UUID clienteId, TipoCuenta tipo, Moneda moneda, NumeroCuenta numero,
                                      Cci cci, EstadoCuenta estado, String motivoBloqueo, Long version) {
        exigir(id, "El id es obligatorio");
        exigir(clienteId, "El cliente es obligatorio");
        exigir(tipo, "El tipo de cuenta es obligatorio");
        exigir(moneda, "La moneda es obligatoria");
        exigir(numero, "El número de cuenta es obligatorio");
        exigir(cci, "El CCI es obligatorio");
        exigir(estado, "El estado es obligatorio");
        return new Cuenta(id, clienteId, tipo, moneda, numero, cci, estado, motivoBloqueo, version);
    }

    /** Bloquear una cuenta ya bloqueada no hace nada: conserva el motivo original. */
    public void bloquear(String motivo) {
        if (estado == EstadoCuenta.CERRADA) {
            throw new CuentaCerradaException();
        }
        if (estado == EstadoCuenta.BLOQUEADA) {
            return;
        }
        this.motivoBloqueo = normalizarMotivo(motivo);
        this.estado = EstadoCuenta.BLOQUEADA;
    }

    /** Desbloquear una cuenta activa no hace nada. */
    public void desbloquear() {
        if (estado == EstadoCuenta.CERRADA) {
            throw new CuentaCerradaException();
        }
        if (estado == EstadoCuenta.ACTIVA) {
            return;
        }
        this.motivoBloqueo = null;
        this.estado = EstadoCuenta.ACTIVA;
    }

    /** Solo una cuenta activa puede recibir o enviar dinero. */
    public boolean puedeOperar() {
        return estado == EstadoCuenta.ACTIVA;
    }

    public void asignarVersion(Long version) {
        this.version = version;
    }

    private static void exigir(Object valor, String mensaje) {
        if (valor == null) {
            throw new IllegalArgumentException(mensaje);
        }
    }

    private static String normalizarMotivo(String motivo) {
        if (motivo == null || motivo.isBlank()) {
            throw new IllegalArgumentException("El motivo del bloqueo es obligatorio");
        }
        String limpio = motivo.trim().replaceAll("\\s+", " ");
        if (limpio.length() > MAX_MOTIVO) {
            throw new IllegalArgumentException("El motivo del bloqueo no puede superar " + MAX_MOTIVO + " caracteres");
        }
        return limpio;
    }

    public UUID id() {
        return id;
    }

    public UUID clienteId() {
        return clienteId;
    }

    public TipoCuenta tipo() {
        return tipo;
    }

    public Moneda moneda() {
        return moneda;
    }

    public NumeroCuenta numero() {
        return numero;
    }

    public Cci cci() {
        return cci;
    }

    public EstadoCuenta estado() {
        return estado;
    }

    public String motivoBloqueo() {
        return motivoBloqueo;
    }

    public Long version() {
        return version;
    }
}
