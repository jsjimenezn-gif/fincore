package pe.fincore.notification_service.infrastructure.controllers;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/** La clave que se envían los servicios internos. Se compara en tiempo constante, para no dar pistas. */
@Component
public class ClaveInterna {

    private final byte[] esperada;

    public ClaveInterna(@Value("${fincore.interno.clave}") String clave) {
        this.esperada = clave.getBytes(StandardCharsets.UTF_8);
    }

    public void exigir(String recibida) {
        if (recibida == null || !MessageDigest.isEqual(esperada, recibida.getBytes(StandardCharsets.UTF_8))) {
            throw new ClaveInternaInvalidaException();
        }
    }
}
