package pe.fincore.auth_service.infrastructure.config;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import org.junit.jupiter.api.Test;
import pe.fincore.auth_service.infrastructure.security.ClavesRsa;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JwtConfigTest {

    @Test
    void sinClaveYSinPermisoElServicioNoArranca() {
        IllegalStateException error = assertThrows(IllegalStateException.class, () -> JwtConfig.elegirClave("", false));
        assertTrue(error.getMessage().contains("FINCORE_JWT_CLAVE_PRIVADA"));
    }

    @Test
    void sinClavePeroConPermisoSeUsaUnaTemporal() {
        RSAKey clave = JwtConfig.elegirClave(null, true);
        assertTrue(clave.isPrivate());
    }

    @Test
    void laMismaClavePemDaElMismoIdentificadorEnCadaReplica() throws Exception {
        KeyPair par = parNuevo();
        String pem = pem("PRIVATE KEY", par.getPrivate().getEncoded());

        RSAKey replicaA = JwtConfig.elegirClave(pem, false);
        RSAKey replicaB = JwtConfig.elegirClave(pem, false);

        assertEquals(replicaA.getKeyID(), replicaB.getKeyID());
        assertEquals(par.getPublic(), replicaA.toRSAPublicKey());
        assertNotNull(replicaA.toPrivateKey());
    }

    @Test
    void unaClaveInvalidaSeRechaza() {
        assertThrows(IllegalArgumentException.class, () -> JwtConfig.elegirClave("no es una clave", false));
    }

    @Test
    void duranteUnaRotacionSePublicanLaActualYLaAnteriorSinPartesPrivadas() throws Exception {
        RSAKey actual = ClavesRsa.temporal();
        KeyPair anterior = parNuevo();

        JWKSet publicas = JwtConfig.juntarClavesPublicas(actual, pem("PUBLIC KEY", anterior.getPublic().getEncoded()));

        assertEquals(2, publicas.getKeys().size());
        assertEquals(actual.getKeyID(), publicas.getKeys().getFirst().getKeyID());
        assertTrue(publicas.getKeys().stream().noneMatch(clave -> clave.isPrivate()));
    }

    @Test
    void sinClaveAnteriorSoloSePublicaLaActual() {
        JWKSet publicas = JwtConfig.juntarClavesPublicas(ClavesRsa.temporal(), "");
        assertEquals(1, publicas.getKeys().size());
        assertFalse(publicas.getKeys().getFirst().isPrivate());
    }

    private static KeyPair parNuevo() throws Exception {
        KeyPairGenerator generador = KeyPairGenerator.getInstance("RSA");
        generador.initialize(2048);
        return generador.generateKeyPair();
    }

    private static String pem(String tipo, byte[] contenido) {
        String base64 = Base64.getMimeEncoder(64, "\n".getBytes()).encodeToString(contenido);
        return "-----BEGIN " + tipo + "-----\n" + base64 + "\n-----END " + tipo + "-----\n";
    }
}
