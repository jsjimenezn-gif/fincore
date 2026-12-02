package pe.fincore.auth_service.infrastructure.security;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.jwk.RSAKey;

import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.RSAPublicKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

/**
 * Lee las claves RSA de firma en formato PEM (el texto que empieza con «-----BEGIN ...-----»).
 * En Azure ese texto vive en Key Vault y llega al servicio como variable de entorno; nunca se escribe en el código.
 */
public final class ClavesRsa {

    private ClavesRsa() {
    }

    /** Clave privada PKCS#8 («BEGIN PRIVATE KEY»). La pública se deduce de ella. */
    public static RSAKey desdeClavePrivadaPem(String pem) {
        try {
            KeyFactory fabrica = KeyFactory.getInstance("RSA");
            var privada = fabrica.generatePrivate(new PKCS8EncodedKeySpec(decodificar(pem, "PRIVATE KEY")));
            if (!(privada instanceof RSAPrivateCrtKey crt)) {
                throw new IllegalArgumentException("La clave privada no es una clave RSA completa (PKCS#8)");
            }
            var publica = (RSAPublicKey) fabrica.generatePublic(new RSAPublicKeySpec(crt.getModulus(), crt.getPublicExponent()));
            return conIdentificador(new RSAKey.Builder(publica).privateKey(crt));
        } catch (GeneralSecurityException e) {
            throw new IllegalArgumentException("La clave privada de firma no es válida", e);
        }
    }

    /** Clave pública X.509 («BEGIN PUBLIC KEY»): por ejemplo, la anterior durante una rotación. */
    public static RSAKey desdeClavePublicaPem(String pem) {
        try {
            var publica = (RSAPublicKey) KeyFactory.getInstance("RSA")
                    .generatePublic(new X509EncodedKeySpec(decodificar(pem, "PUBLIC KEY")));
            return conIdentificador(new RSAKey.Builder(publica));
        } catch (GeneralSecurityException | ClassCastException e) {
            throw new IllegalArgumentException("La clave pública no es válida", e);
        }
    }

    /** Par nuevo en memoria. Solo para desarrollo y pruebas: se pierde al reiniciar. */
    public static RSAKey temporal() {
        try {
            KeyPairGenerator generador = KeyPairGenerator.getInstance("RSA");
            generador.initialize(2048);
            KeyPair par = generador.generateKeyPair();
            return conIdentificador(new RSAKey.Builder((RSAPublicKey) par.getPublic()).privateKey(par.getPrivate()));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("No se pudo generar la clave temporal", e);
        }
    }

    private static RSAKey conIdentificador(RSAKey.Builder constructor) {
        try {
            // El «kid» se calcula de la propia clave: la misma clave da siempre el mismo identificador en todas las réplicas.
            return constructor.keyIDFromThumbprint().build();
        } catch (JOSEException e) {
            throw new IllegalStateException("No se pudo calcular el identificador de la clave", e);
        }
    }

    private static byte[] decodificar(String pem, String tipo) {
        String base64 = pem
                .replace("-----BEGIN " + tipo + "-----", "")
                .replace("-----END " + tipo + "-----", "")
                .replaceAll("\\s", "");
        if (base64.isEmpty() || base64.contains("-----")) {
            throw new IllegalArgumentException("Se esperaba un texto PEM de tipo «" + tipo + "»");
        }
        return Base64.getDecoder().decode(base64);
    }
}
