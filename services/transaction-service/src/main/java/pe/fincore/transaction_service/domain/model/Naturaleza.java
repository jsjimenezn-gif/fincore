package pe.fincore.transaction_service.domain.model;

/**
 * ACREEDORA: cuentas de los clientes (el banco les debe ese dinero): un crédito suma y un débito resta.
 * DEUDORA: cuentas propias del banco, como la caja: un débito suma y un crédito resta.
 */
public enum Naturaleza {
    ACREEDORA,
    DEUDORA
}
