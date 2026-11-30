package pe.fincore.interbank_service.domain.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReglasDeCamaraTest {

    @Test
    void unCciDeUnBancoConocidoSeAcepta() {
        assertEquals(EstadoDeEnvio.ACEPTADA, ReglasDeCamara.decidir("00200112345678901234").estado());
        assertEquals(EstadoDeEnvio.ACEPTADA, ReglasDeCamara.decidir("00300112345678901234").estado());
        assertEquals(EstadoDeEnvio.ACEPTADA, ReglasDeCamara.decidir("00900112345678901234").estado());
        assertEquals(EstadoDeEnvio.ACEPTADA, ReglasDeCamara.decidir("01100112345678901234").estado());
    }

    @Test
    void unCciQueTerminaEnCuatroCerosSeRechazaPorCuentaInexistente() {
        Decision decision = ReglasDeCamara.decidir("00200112345678900000");

        assertEquals(EstadoDeEnvio.RECHAZADA, decision.estado());
        assertTrue(decision.motivo().contains("inexistente"));
    }

    @Test
    void unCciQueTerminaEnCuatroNuevesNuncaResponde() {
        Decision decision = ReglasDeCamara.decidir("00200112345678909999");

        assertEquals(EstadoDeEnvio.PENDIENTE, decision.estado());
    }

    @Test
    void unBancoDesconocidoSeRechaza() {
        Decision decision = ReglasDeCamara.decidir("77700112345678901234");

        assertEquals(EstadoDeEnvio.RECHAZADA, decision.estado());
        assertTrue(decision.motivo().contains("entidad"));
    }

    @Test
    void unCciMalFormadoSeRechaza() {
        assertEquals(EstadoDeEnvio.RECHAZADA, ReglasDeCamara.decidir("123").estado());
        assertEquals(EstadoDeEnvio.RECHAZADA, ReglasDeCamara.decidir(null).estado());
        assertEquals(EstadoDeEnvio.RECHAZADA, ReglasDeCamara.decidir("0020011234567890123X").estado());
    }
}
