package pe.fincore.customer_service.domain.model;

import java.util.UUID;

public class Cliente {

    private static final int MAX_NOMBRE = 80;

    private final UUID id;
    private final Documento documento;
    private final String nombres;
    private final String apellidos;
    private Correo correo;
    private Telefono telefono;
    private EstadoCliente estado;
    private Long version;

    private Cliente(UUID id, Documento documento, String nombres, String apellidos,
                    Correo correo, Telefono telefono, EstadoCliente estado, Long version) {
        this.id = id;
        this.documento = documento;
        this.nombres = nombres;
        this.apellidos = apellidos;
        this.correo = correo;
        this.telefono = telefono;
        this.estado = estado;
        this.version = version;
    }

    /** Registra un cliente NUEVO: queda activo. */
    public static Cliente registrar(Documento documento, String nombres, String apellidos,
                                    Correo correo, Telefono telefono) {
        exigir(documento, "El documento es obligatorio");
        exigir(correo, "El correo es obligatorio");
        exigir(telefono, "El teléfono es obligatorio");
        return new Cliente(UUID.randomUUID(), documento, normalizarNombre(nombres, "Los nombres"),
                normalizarNombre(apellidos, "Los apellidos"), correo, telefono, EstadoCliente.ACTIVO, null);
    }

    /** Reconstruye un cliente que YA existía (por ejemplo, leído de la base de datos). */
    public static Cliente reconstituir(UUID id, Documento documento, String nombres, String apellidos,
                                       Correo correo, Telefono telefono, EstadoCliente estado, Long version) {
        exigir(id, "El id es obligatorio");
        exigir(documento, "El documento es obligatorio");
        exigir(correo, "El correo es obligatorio");
        exigir(telefono, "El teléfono es obligatorio");
        exigir(estado, "El estado es obligatorio");
        return new Cliente(id, documento, normalizarNombre(nombres, "Los nombres"),
                normalizarNombre(apellidos, "Los apellidos"), correo, telefono, estado, version);
    }

    public void actualizarContacto(Correo nuevoCorreo, Telefono nuevoTelefono) {
        if (estado != EstadoCliente.ACTIVO) {
            throw new ClienteInactivoException();
        }
        exigir(nuevoCorreo, "El correo es obligatorio");
        exigir(nuevoTelefono, "El teléfono es obligatorio");
        this.correo = nuevoCorreo;
        this.telefono = nuevoTelefono;
    }

    /** Es idempotente: desactivar a un cliente ya inactivo no hace nada. */
    public void desactivar() {
        this.estado = EstadoCliente.INACTIVO;
    }

    public boolean estaActivo() {
        return estado == EstadoCliente.ACTIVO;
    }

    public void asignarVersion(Long version) {
        this.version = version;
    }

    private static void exigir(Object valor, String mensaje) {
        if (valor == null) {
            throw new IllegalArgumentException(mensaje);
        }
    }

    private static String normalizarNombre(String valor, String campo) {
        if (valor == null || valor.isBlank()) {
            throw new IllegalArgumentException(campo + " son obligatorios");
        }
        String limpio = valor.trim().replaceAll("\\s+", " ");
        if (limpio.length() > MAX_NOMBRE) {
            throw new IllegalArgumentException(campo + " no pueden superar " + MAX_NOMBRE + " caracteres");
        }
        return limpio;
    }

    public UUID id() {
        return id;
    }

    public Documento documento() {
        return documento;
    }

    public String nombres() {
        return nombres;
    }

    public String apellidos() {
        return apellidos;
    }

    public Correo correo() {
        return correo;
    }

    public Telefono telefono() {
        return telefono;
    }

    public EstadoCliente estado() {
        return estado;
    }

    public Long version() {
        return version;
    }
}
