package pe.fincore.account_service.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import pe.fincore.account_service.domain.model.EstadoCuenta;
import pe.fincore.account_service.domain.model.Moneda;
import pe.fincore.account_service.domain.model.TipoCuenta;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "cuentas")
public class CuentaJpaEntity {

    @Id
    private UUID id;

    @Column(name = "customer_id", nullable = false)
    private UUID customerId;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo", nullable = false, length = 20)
    private TipoCuenta tipo;

    @Enumerated(EnumType.STRING)
    @Column(name = "moneda", nullable = false, length = 3)
    private Moneda moneda;

    @Column(name = "numero_cuenta", nullable = false, length = 12)
    private String numeroCuenta;

    @Column(name = "cci", nullable = false, length = 20)
    private String cci;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado", nullable = false, length = 20)
    private EstadoCuenta estado;

    @Column(name = "motivo_bloqueo", length = 200)
    private String motivoBloqueo;

    @Column(name = "abierta_en", updatable = false)
    private Instant abiertaEn;

    @Version
    @Column(name = "version")
    private Long version;

    protected CuentaJpaEntity() {
    }

    public CuentaJpaEntity(UUID id, UUID customerId, TipoCuenta tipo, Moneda moneda, String numeroCuenta,
                           String cci, EstadoCuenta estado, String motivoBloqueo, Long version) {
        this.id = id;
        this.customerId = customerId;
        this.tipo = tipo;
        this.moneda = moneda;
        this.numeroCuenta = numeroCuenta;
        this.cci = cci;
        this.estado = estado;
        this.motivoBloqueo = motivoBloqueo;
        this.version = version;
    }

    @PrePersist
    void antesDePersistir() {
        if (abiertaEn == null) {
            abiertaEn = Instant.now();
        }
    }

    public UUID getId() {
        return id;
    }

    public UUID getCustomerId() {
        return customerId;
    }

    public TipoCuenta getTipo() {
        return tipo;
    }

    public Moneda getMoneda() {
        return moneda;
    }

    public String getNumeroCuenta() {
        return numeroCuenta;
    }

    public String getCci() {
        return cci;
    }

    public EstadoCuenta getEstado() {
        return estado;
    }

    public String getMotivoBloqueo() {
        return motivoBloqueo;
    }

    public Long getVersion() {
        return version;
    }
}
