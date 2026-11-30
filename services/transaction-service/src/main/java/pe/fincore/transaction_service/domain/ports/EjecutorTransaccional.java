package pe.fincore.transaction_service.domain.ports;

import java.util.function.Supplier;

/** Ejecuta un bloque de trabajo como UNA sola transacción: o todo se guarda, o nada. */
public interface EjecutorTransaccional {

    <T> T ejecutar(Supplier<T> operacion);
}
