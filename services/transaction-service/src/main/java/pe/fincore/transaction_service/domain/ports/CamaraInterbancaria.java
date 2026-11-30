package pe.fincore.transaction_service.domain.ports;

import pe.fincore.transaction_service.domain.model.RegistroRemoto;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface CamaraInterbancaria {

    /** Envía la orden. Lanza CamaraNoDisponibleException si no se pudo entregar. */
    void enviar(EnvioACamara envio);

    RespuestaDeCamara consultar(UUID referencia);

    /** Todo lo que la cámara tiene registrado de ese día, para la conciliación. */
    List<RegistroRemoto> listarDelDia(LocalDate fecha);
}
