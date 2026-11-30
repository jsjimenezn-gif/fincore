package pe.fincore.transaction_service.domain.model;

import java.util.UUID;

/**
 * El saldo de una cuenta en el libro contable. Aquí viven los saldos de FinCore.
 * Garantías: el saldo nunca es negativo y lo reservado nunca supera al saldo.
 */
public class CuentaLedger {

    private final UUID cuentaId;
    private final Moneda moneda;
    private final Naturaleza naturaleza;
    private Dinero saldoContable;
    private Dinero saldoReservado;
    private Long version;

    private CuentaLedger(UUID cuentaId, Moneda moneda, Naturaleza naturaleza,
                         Dinero saldoContable, Dinero saldoReservado, Long version) {
        this.cuentaId = cuentaId;
        this.moneda = moneda;
        this.naturaleza = naturaleza;
        this.saldoContable = saldoContable;
        this.saldoReservado = saldoReservado;
        this.version = version;
    }

    /** Cuenta NUEVA de un cliente: saldo cero. */
    public static CuentaLedger abrirDeCliente(UUID cuentaId, Moneda moneda) {
        return nueva(cuentaId, moneda, Naturaleza.ACREEDORA);
    }

    /** Cuenta propia del banco (por ejemplo, la caja): saldo cero. */
    public static CuentaLedger abrirDelBanco(UUID cuentaId, Moneda moneda) {
        return nueva(cuentaId, moneda, Naturaleza.DEUDORA);
    }

    private static CuentaLedger nueva(UUID cuentaId, Moneda moneda, Naturaleza naturaleza) {
        if (cuentaId == null || moneda == null) {
            throw new IllegalArgumentException("La cuenta y la moneda son obligatorias");
        }
        return new CuentaLedger(cuentaId, moneda, naturaleza, Dinero.cero(moneda), Dinero.cero(moneda), null);
    }

    /** Reconstruye una cuenta que YA existía (por ejemplo, leída de la base de datos). */
    public static CuentaLedger reconstituir(UUID cuentaId, Moneda moneda, Naturaleza naturaleza,
                                            Dinero saldoContable, Dinero saldoReservado, Long version) {
        if (cuentaId == null || moneda == null || naturaleza == null || saldoContable == null || saldoReservado == null) {
            throw new IllegalArgumentException("Todos los datos de la cuenta son obligatorios");
        }
        if (saldoContable.moneda() != moneda || saldoReservado.moneda() != moneda) {
            throw new IllegalArgumentException("Los saldos deben estar en la moneda de la cuenta");
        }
        if (saldoReservado.esMayorQue(saldoContable)) {
            throw new IllegalArgumentException("Lo reservado no puede superar al saldo");
        }
        return new CuentaLedger(cuentaId, moneda, naturaleza, saldoContable, saldoReservado, version);
    }

    /** Lo que realmente se puede usar: el saldo menos lo reservado. */
    public Dinero saldoDisponible() {
        return saldoContable.restar(saldoReservado);
    }

    /** Falla (sin cambiar nada) si un débito por ese monto no es posible. */
    public void verificarPuedeDebitar(Dinero monto) {
        exigirMontoValido(monto);
        if (naturaleza == Naturaleza.ACREEDORA && saldoDisponible().esMenorQue(monto)) {
            throw new FondosInsuficientesException();
        }
    }

    /** Falla (sin cambiar nada) si un crédito por ese monto no es posible. */
    public void verificarPuedeAcreditar(Dinero monto) {
        exigirMontoValido(monto);
        if (naturaleza == Naturaleza.DEUDORA && saldoDisponible().esMenorQue(monto)) {
            throw new FondosInsuficientesException();
        }
    }

    /** Débito: en una cuenta de cliente resta; en una cuenta del banco suma. */
    public void debitar(Dinero monto) {
        verificarPuedeDebitar(monto);
        saldoContable = naturaleza == Naturaleza.ACREEDORA ? saldoContable.restar(monto) : saldoContable.sumar(monto);
    }

    /** Crédito: en una cuenta de cliente suma; en una cuenta del banco resta. */
    public void acreditar(Dinero monto) {
        verificarPuedeAcreditar(monto);
        saldoContable = naturaleza == Naturaleza.ACREEDORA ? saldoContable.sumar(monto) : saldoContable.restar(monto);
    }

    /** Aparta dinero para una operación en curso: sigue siendo del cliente, pero ya no puede usarlo. */
    public void reservar(Dinero monto) {
        exigirMontoValido(monto);
        exigirCuentaDeCliente();
        if (saldoDisponible().esMenorQue(monto)) {
            throw new FondosInsuficientesException();
        }
        saldoReservado = saldoReservado.sumar(monto);
    }

    /** La operación no se hizo: el dinero apartado vuelve a estar disponible. */
    public void liberarReserva(Dinero monto) {
        exigirMontoValido(monto);
        exigirCuentaDeCliente();
        if (saldoReservado.esMenorQue(monto)) {
            throw new IllegalArgumentException("No hay tanto dinero reservado");
        }
        saldoReservado = saldoReservado.restar(monto);
    }

    /** La operación se hizo: el dinero apartado SALE de la cuenta. */
    public void confirmarReserva(Dinero monto) {
        exigirMontoValido(monto);
        exigirCuentaDeCliente();
        if (saldoReservado.esMenorQue(monto)) {
            throw new IllegalArgumentException("No hay tanto dinero reservado");
        }
        saldoReservado = saldoReservado.restar(monto);
        saldoContable = saldoContable.restar(monto);
    }

    private void exigirCuentaDeCliente() {
        if (naturaleza != Naturaleza.ACREEDORA) {
            throw new IllegalArgumentException("Solo las cuentas de clientes admiten reservas");
        }
    }

    public void asignarVersion(Long version) {
        this.version = version;
    }

    private void exigirMontoValido(Dinero monto) {
        if (monto == null || !monto.esMayorQueCero()) {
            throw new IllegalArgumentException("El monto debe ser mayor que cero");
        }
        if (monto.moneda() != moneda) {
            throw new IllegalArgumentException("El monto debe estar en la moneda de la cuenta");
        }
    }

    public UUID cuentaId() {
        return cuentaId;
    }

    public Moneda moneda() {
        return moneda;
    }

    public Naturaleza naturaleza() {
        return naturaleza;
    }

    public Dinero saldoContable() {
        return saldoContable;
    }

    public Dinero saldoReservado() {
        return saldoReservado;
    }

    public Long version() {
        return version;
    }
}
