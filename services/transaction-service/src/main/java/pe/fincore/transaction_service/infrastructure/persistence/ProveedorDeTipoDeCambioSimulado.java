package pe.fincore.transaction_service.infrastructure.persistence;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import pe.fincore.transaction_service.domain.model.TipoDeCambio;
import pe.fincore.transaction_service.domain.ports.ProveedorDeTipoDeCambio;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * SIMULADO: parte de un precio de referencia fijo y le aplica el margen (spread) del banco. En producción se
 * reemplazaría por la consulta a un proveedor de precios real, sin tocar el resto del programa.
 */
@Component
public class ProveedorDeTipoDeCambioSimulado implements ProveedorDeTipoDeCambio {

    private final TipoDeCambio tipo;

    public ProveedorDeTipoDeCambioSimulado(@Value("${fincore.cambio.referencia}") BigDecimal referencia,
                                           @Value("${fincore.cambio.spread}") BigDecimal spread) {
        BigDecimal mitad = spread.divide(BigDecimal.valueOf(2));
        BigDecimal compra = referencia.multiply(BigDecimal.ONE.subtract(mitad)).setScale(4, RoundingMode.HALF_UP);
        BigDecimal venta = referencia.multiply(BigDecimal.ONE.add(mitad)).setScale(4, RoundingMode.HALF_UP);
        this.tipo = new TipoDeCambio(compra, venta);
    }

    @Override
    public TipoDeCambio actual() {
        return tipo;
    }
}
