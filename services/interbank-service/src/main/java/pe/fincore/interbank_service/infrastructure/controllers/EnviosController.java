package pe.fincore.interbank_service.infrastructure.controllers;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import pe.fincore.interbank_service.application.services.EnviosService;
import pe.fincore.interbank_service.application.services.EnviosService.Recepcion;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Solo lo usan los demás servicios: todo se protege con la clave interna. */
@RestController
public class EnviosController {

    private static final String CABECERA = "X-Internal-Key";

    private final EnviosService envios;
    private final ClaveInterna claveInterna;

    public EnviosController(EnviosService envios, ClaveInterna claveInterna) {
        this.envios = envios;
        this.claveInterna = claveInterna;
    }

    /** 202: la orden quedó recibida y se responderá más tarde. 200: era una orden repetida. */
    @PostMapping("/envios")
    public ResponseEntity<EnvioResponse> recibir(@RequestHeader(name = CABECERA, required = false) String clave,
                                                 @RequestBody EnvioRecibido orden) {
        claveInterna.exigir(clave);
        Recepcion recepcion = envios.recibir(orden.referencia(), orden.cciDestino(), orden.monto(), orden.moneda());
        return ResponseEntity.status(recepcion.nuevo() ? HttpStatus.ACCEPTED : HttpStatus.OK)
                .body(EnvioResponse.de(recepcion.envio()));
    }

    @GetMapping("/envios/{referencia}")
    public EnvioResponse consultar(@RequestHeader(name = CABECERA, required = false) String clave,
                                   @PathVariable UUID referencia) {
        claveInterna.exigir(clave);
        return EnvioResponse.de(envios.consultar(referencia));
    }

    @GetMapping("/envios")
    public List<EnvioResponse> delDia(@RequestHeader(name = CABECERA, required = false) String clave,
                                      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha) {
        claveInterna.exigir(clave);
        return envios.delDia(fecha).stream().map(EnvioResponse::de).toList();
    }
}
