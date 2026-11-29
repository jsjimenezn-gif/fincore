package pe.fincore.auth_service.infrastructure.persistence;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import pe.fincore.auth_service.domain.model.EstadoUsuario;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

@Entity
@Table(name = "usuarios")
public class UsuarioJpaEntity {

    @Id
    private UUID id;

    @Column(name = "username", nullable = false, length = 60)
    private String username;

    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado", nullable = false, length = 20)
    private EstadoUsuario estado;

    @Column(name = "intentos_fallidos", nullable = false)
    private int intentosFallidos;

    @Column(name = "bloqueado_hasta")
    private Instant bloqueadoHasta;

    @Column(name = "customer_id")
    private UUID customerId;

    @Column(name = "creado_en", updatable = false)
    private Instant creadoEn;

    @Version
    @Column(name = "version")
    private Long version;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "usuario_roles", joinColumns = @JoinColumn(name = "usuario_id"))
    @Column(name = "rol_id")
    private Set<Short> rolIds = new HashSet<>();

    protected UsuarioJpaEntity() {
    }

    public UsuarioJpaEntity(UUID id, String username, String passwordHash, EstadoUsuario estado,
                            int intentosFallidos, Instant bloqueadoHasta, UUID customerId,
                            Long version, Set<Short> rolIds) {
        this.id = id;
        this.username = username;
        this.passwordHash = passwordHash;
        this.estado = estado;
        this.intentosFallidos = intentosFallidos;
        this.bloqueadoHasta = bloqueadoHasta;
        this.customerId = customerId;
        this.version = version;
        this.rolIds = new HashSet<>(rolIds);
    }

    @PrePersist
    void antesDePersistir() {
        if (creadoEn == null) {
            creadoEn = Instant.now();
        }
    }

    public UUID getId() {
        return id;
    }

    public String getUsername() {
        return username;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public EstadoUsuario getEstado() {
        return estado;
    }

    public int getIntentosFallidos() {
        return intentosFallidos;
    }

    public Instant getBloqueadoHasta() {
        return bloqueadoHasta;
    }

    public UUID getCustomerId() {
        return customerId;
    }

    public Long getVersion() {
        return version;
    }

    public Set<Short> getRolIds() {
        return rolIds;
    }
}
