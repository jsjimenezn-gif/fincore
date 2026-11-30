package pe.fincore.transaction_service.domain.model;

/** Máximo por operación y máximo por día para un tipo de cuenta en una moneda. */
public record LimiteOperativo(Moneda moneda, TipoCuenta tipoCuenta, Dinero maxPorOperacion, Dinero maxDiario) {

    public LimiteOperativo {
        if (moneda == null || tipoCuenta == null || maxPorOperacion == null || maxDiario == null) {
            throw new IllegalArgumentException("Todos los datos del límite son obligatorios");
        }
        if (maxPorOperacion.moneda() != moneda || maxDiario.moneda() != moneda) {
            throw new IllegalArgumentException("Los límites deben estar en la moneda indicada");
        }
        if (!maxPorOperacion.esMayorQueCero() || maxDiario.esMenorQue(maxPorOperacion)) {
            throw new IllegalArgumentException("El límite diario no puede ser menor que el límite por operación");
        }
    }

    /** Lanza LimiteExcedidoException si el monto, solo o sumado a lo ya movido hoy, pasa algún límite. */
    public void verificar(Dinero monto, Dinero acumuladoDelDia) {
        if (monto.moneda() != moneda || acumuladoDelDia.moneda() != moneda) {
            throw new IllegalArgumentException("El monto debe estar en la moneda del límite");
        }
        if (monto.esMayorQue(maxPorOperacion)) {
            throw new LimiteExcedidoException("El monto supera el límite por operación");
        }
        if (acumuladoDelDia.sumar(monto).esMayorQue(maxDiario)) {
            throw new LimiteExcedidoException("El monto supera el límite diario");
        }
    }
}
