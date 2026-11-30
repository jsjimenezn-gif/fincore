package pe.fincore.transaction_service;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import pe.fincore.transaction_service.domain.model.RegistroRemoto;
import pe.fincore.transaction_service.domain.ports.CamaraInterbancaria;
import pe.fincore.transaction_service.domain.ports.CamaraNoDisponibleException;
import pe.fincore.transaction_service.domain.ports.EnvioACamara;
import pe.fincore.transaction_service.domain.ports.RespuestaDeCamara;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

/** Una «cámara interbancaria de mentira»: la prueba decide qué responde y puede hacerla fallar. */
@TestConfiguration
public class CamaraDePrueba {

    public static final Map<UUID, RespuestaDeCamara> RESPUESTAS = new ConcurrentHashMap<>();
    public static final List<UUID> ENVIOS = new CopyOnWriteArrayList<>();
    public static final List<RegistroRemoto> DEL_DIA = new CopyOnWriteArrayList<>();
    public static final AtomicBoolean FALLAR_ENVIO = new AtomicBoolean(false);

    public static void reiniciar() {
        RESPUESTAS.clear();
        ENVIOS.clear();
        DEL_DIA.clear();
        FALLAR_ENVIO.set(false);
    }

    public static void responder(UUID referencia, String estado, String motivo) {
        RESPUESTAS.put(referencia, new RespuestaDeCamara(estado, motivo));
    }

    @Bean
    @Primary
    CamaraInterbancaria camaraDePrueba() {
        return new CamaraInterbancaria() {
            @Override
            public void enviar(EnvioACamara envio) {
                if (FALLAR_ENVIO.get()) {
                    throw new CamaraNoDisponibleException(new IllegalStateException("simulado"));
                }
                ENVIOS.add(envio.referencia());
            }

            @Override
            public RespuestaDeCamara consultar(UUID referencia) {
                return RESPUESTAS.getOrDefault(referencia, new RespuestaDeCamara("PENDIENTE", null));
            }

            @Override
            public List<RegistroRemoto> listarDelDia(LocalDate fecha) {
                return List.copyOf(DEL_DIA);
            }
        };
    }
}
