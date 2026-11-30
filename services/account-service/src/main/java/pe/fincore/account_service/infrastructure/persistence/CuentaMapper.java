package pe.fincore.account_service.infrastructure.persistence;

import pe.fincore.account_service.domain.model.Cci;
import pe.fincore.account_service.domain.model.Cuenta;
import pe.fincore.account_service.domain.model.NumeroCuenta;

final class CuentaMapper {

    private CuentaMapper() {
    }

    static CuentaJpaEntity aEntidad(Cuenta cuenta) {
        return new CuentaJpaEntity(cuenta.id(), cuenta.clienteId(), cuenta.tipo(), cuenta.moneda(),
                cuenta.numero().valor(), cuenta.cci().valor(), cuenta.estado(), cuenta.motivoBloqueo(),
                cuenta.version());
    }

    static Cuenta aDominio(CuentaJpaEntity entidad) {
        return Cuenta.reconstituir(entidad.getId(), entidad.getCustomerId(), entidad.getTipo(), entidad.getMoneda(),
                new NumeroCuenta(entidad.getNumeroCuenta()), new Cci(entidad.getCci()), entidad.getEstado(),
                entidad.getMotivoBloqueo(), entidad.getVersion());
    }
}
