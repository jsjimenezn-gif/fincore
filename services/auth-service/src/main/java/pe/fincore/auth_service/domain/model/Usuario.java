package pe.fincore.auth_service.domain.model;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

public class Usuario {

    public static final int MAX_INTENTOS_FALLIDOS = 5;
    public static final Duration DURACION_BLOQUEO = Duration.ofMinutes(15);

    private final UUID id;
    private final String username;
    private final String passwordHash;
    private final Set<Rol> roles;
    private final UUID customerId;
    private EstadoUsuario estado;
    private int intentosFallidos;
    private Instant bloqueadoHasta;
    // Versión de concurrencia: la asigna la persistencia; el dominio solo la transporta.
    private Long version;

    private Usuario(UUID id, String username, String passwordHash, Set<Rol> roles, UUID customerId) {
        this.id = id;
        this.username = username;
        this.passwordHash = passwordHash;
        this.roles = roles;
        this.customerId = customerId;
        this.estado = EstadoUsuario.ACTIVO;
        this.intentosFallidos = 0;
        this.bloqueadoHasta = null;
        this.version = null;
    }

    /** Crea un usuario NUEVO: genera su ID, queda activo y sin intentos fallidos. */
    public static Usuario crear(String username, String passwordHash, Set<Rol> roles, UUID customerId) {
        validar(username, passwordHash, roles);
        return new Usuario(UUID.randomUUID(), normalizarUsername(username), passwordHash,
                Set.copyOf(roles), customerId);
    }

    /** Reconstruye un usuario que YA existía (por ejemplo, leído de la base de datos). */
    public static Usuario reconstituir(UUID id, String username, String passwordHash, Set<Rol> roles,
                                       UUID customerId, EstadoUsuario estado, int intentosFallidos,
                                       Instant bloqueadoHasta, Long version) {
        if (id == null) {
            throw new IllegalArgumentException("El id es obligatorio");
        }
        if (estado == null) {
            throw new IllegalArgumentException("El estado es obligatorio");
        }
        if (intentosFallidos < 0) {
            throw new IllegalArgumentException("Los intentos fallidos no pueden ser negativos");
        }
        validar(username, passwordHash, roles);
        Usuario usuario = new Usuario(id, username, passwordHash, Set.copyOf(roles), customerId);
        usuario.estado = estado;
        usuario.intentosFallidos = intentosFallidos;
        usuario.bloqueadoHasta = bloqueadoHasta;
        usuario.version = version;
        return usuario;
    }

    public static String normalizarUsername(String username) {
        return username.trim().toLowerCase(Locale.ROOT);
    }

    private static void validar(String username, String passwordHash, Set<Rol> roles) {
        if (username == null || username.isBlank()) {
            throw new IllegalArgumentException("El username es obligatorio");
        }
        if (passwordHash == null || passwordHash.isBlank()) {
            throw new IllegalArgumentException("El hash de la contraseña es obligatorio");
        }
        if (roles == null || roles.isEmpty()) {
            throw new IllegalArgumentException("El usuario debe tener al menos un rol");
        }
    }

    public boolean estaBloqueado(Instant ahora) {
        return bloqueadoHasta != null && ahora.isBefore(bloqueadoHasta);
    }

    public boolean puedeIniciarSesion(Instant ahora) {
        return estado == EstadoUsuario.ACTIVO && !estaBloqueado(ahora);
    }

    public void registrarIntentoFallido(Instant ahora) {
        if (estaBloqueado(ahora)) {
            return;
        }
        intentosFallidos++;
        if (intentosFallidos >= MAX_INTENTOS_FALLIDOS) {
            bloqueadoHasta = ahora.plus(DURACION_BLOQUEO);
            intentosFallidos = 0;
        }
    }

    public void registrarLoginExitoso() {
        intentosFallidos = 0;
        bloqueadoHasta = null;
    }

    public void desactivar() {
        estado = EstadoUsuario.INACTIVO;
    }

    public void asignarVersion(Long version) {
        this.version = version;
    }

    public UUID id() {
        return id;
    }

    public String username() {
        return username;
    }

    public String passwordHash() {
        return passwordHash;
    }

    public Set<Rol> roles() {
        return roles;
    }

    public UUID customerId() {
        return customerId;
    }

    public EstadoUsuario estado() {
        return estado;
    }

    public int intentosFallidos() {
        return intentosFallidos;
    }

    public Instant bloqueadoHasta() {
        return bloqueadoHasta;
    }

    public Long version() {
        return version;
    }
}
