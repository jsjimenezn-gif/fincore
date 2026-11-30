package pe.fincore.transaction_service;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import pe.fincore.transaction_service.domain.model.Moneda;
import pe.fincore.transaction_service.domain.model.TipoCuenta;
import pe.fincore.transaction_service.domain.ports.CuentaGateway;
import pe.fincore.transaction_service.domain.ports.DatosDeCuenta;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** «account-service de mentira» para las pruebas: las cuentas se registran aquí, en memoria. */
@TestConfiguration
public class CuentasDePrueba {

    private static final Map<UUID, DatosDeCuenta> CUENTAS = new ConcurrentHashMap<>();

    public static UUID registrar(Moneda moneda, TipoCuenta tipo, boolean activa) {
        UUID id = UUID.randomUUID();
        CUENTAS.put(id, new DatosDeCuenta(id, UUID.randomUUID(), moneda, tipo, activa));
        return id;
    }

    /** Una cuenta de ahorro, activa. */
    public static UUID registrar(Moneda moneda) {
        return registrar(moneda, TipoCuenta.AHORRO, true);
    }

    /** Una cuenta activa de un cliente conocido (para probar operaciones entre cuentas del mismo cliente). */
    public static UUID registrarDeCliente(UUID clienteId, Moneda moneda, TipoCuenta tipo) {
        UUID id = UUID.randomUUID();
        CUENTAS.put(id, new DatosDeCuenta(id, clienteId, moneda, tipo, true));
        return id;
    }

    @Bean
    @Primary
    CuentaGateway cuentaGatewayDePrueba() {
        return id -> Optional.ofNullable(CUENTAS.get(id));
    }
}
