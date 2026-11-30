package pe.fincore.interbank_service.application.services;

import pe.fincore.interbank_service.application.exceptions.EnvioNoEncontradoException;
import pe.fincore.interbank_service.domain.model.Decision;
import pe.fincore.interbank_service.domain.model.Envio;
import pe.fincore.interbank_service.domain.model.EstadoDeEnvio;
import pe.fincore.interbank_service.domain.model.ReglasDeCamara;
import pe.fincore.interbank_service.domain.ports.EnvioRepository;
import pe.fincore.interbank_service.domain.ports.Reloj;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public class EnviosService {

    private final EnvioRepository envios;
    private final Reloj reloj;
    private final Duration demora;

    public EnviosService(EnvioRepository envios, Reloj reloj, Duration demora) {
        this.envios = envios;
        this.reloj = reloj;
        this.demora = demora;
    }

    public record Recepcion(Envio envio, boolean nuevo) {
    }

    /** Recibe una orden. Si la referencia ya existía, no se duplica: se devuelve la que estaba. */
    public Recepcion recibir(UUID referencia, String cciDestino, BigDecimal monto, String moneda) {
        Envio nuevo = new Envio(referencia, cciDestino, monto, moneda, EstadoDeEnvio.PENDIENTE, null, reloj.ahora(), null);
        boolean esNuevo = envios.insertarSiNoExiste(nuevo);
        Envio guardado = envios.buscar(referencia).orElseThrow(EnvioNoEncontradoException::new);
        return new Recepcion(guardado, esNuevo);
    }

    public Envio consultar(UUID referencia) {
        Envio envio = envios.buscar(referencia).orElseThrow(EnvioNoEncontradoException::new);
        return resolverSiCorresponde(envio);
    }

    public List<Envio> delDia(LocalDate fecha) {
        return envios.delDia(fecha).stream().map(this::resolverSiCorresponde).toList();
    }

    /** La «respuesta» llega cuando ya pasó la demora: ahí se decide y queda guardada. */
    private Envio resolverSiCorresponde(Envio envio) {
        if (envio.estado() != EstadoDeEnvio.PENDIENTE) {
            return envio;
        }
        Instant ahora = reloj.ahora();
        if (ahora.isBefore(envio.recibidoEn().plus(demora))) {
            return envio;
        }
        Decision decision = ReglasDeCamara.decidir(envio.cciDestino());
        if (decision.estado() == EstadoDeEnvio.PENDIENTE) {
            return envio;
        }
        envios.resolver(envio.referencia(), decision.estado(), decision.motivo(), ahora);
        return envios.buscar(envio.referencia()).orElse(envio);
    }
}
