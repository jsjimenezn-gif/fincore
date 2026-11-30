package pe.fincore.account_service.infrastructure.persistence;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import pe.fincore.account_service.TestcontainersConfiguration;
import pe.fincore.account_service.domain.model.Cuenta;
import pe.fincore.account_service.domain.model.EstadoCuenta;
import pe.fincore.account_service.domain.model.Moneda;
import pe.fincore.account_service.domain.model.NumeroCuenta;
import pe.fincore.account_service.domain.model.TipoCuenta;
import pe.fincore.account_service.domain.ports.ConflictoDeConcurrenciaException;
import pe.fincore.account_service.domain.ports.CuentaRepository;
import pe.fincore.account_service.domain.ports.GeneradorNumeroCuenta;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
class CuentaPersistenciaAdapterTest {

    @Autowired
    private CuentaRepository repositorio;
    @Autowired
    private GeneradorNumeroCuenta generador;

    private Cuenta nuevaCuenta(UUID cliente) {
        return Cuenta.abrir(cliente, TipoCuenta.AHORRO, Moneda.PEN, generador.siguiente());
    }

    @Test
    void guardaYRecuperaPorIdPorNumeroYPorCliente() {
        UUID cliente = UUID.randomUUID();
        Cuenta primera = nuevaCuenta(cliente);
        Cuenta segunda = Cuenta.abrir(cliente, TipoCuenta.CORRIENTE, Moneda.USD, generador.siguiente());

        repositorio.guardar(primera);
        repositorio.guardar(segunda);

        Cuenta porId = repositorio.buscarPorId(primera.id()).orElseThrow();
        assertEquals(primera.cci(), porId.cci());
        assertEquals(EstadoCuenta.ACTIVA, porId.estado());
        assertEquals(segunda.id(), repositorio.buscarPorNumero(segunda.numero()).orElseThrow().id());
        List<Cuenta> delCliente = repositorio.buscarPorCliente(cliente);
        assertEquals(2, delCliente.size());
        assertEquals(Moneda.PEN, delCliente.get(0).moneda());
        assertEquals(Moneda.USD, delCliente.get(1).moneda());
    }

    @Test
    void buscarAlgoQueNoExisteDevuelveVacio() {
        assertTrue(repositorio.buscarPorId(UUID.randomUUID()).isEmpty());
        assertTrue(repositorio.buscarPorNumero(new NumeroCuenta("000000000000")).isEmpty());
        assertTrue(repositorio.buscarPorCliente(UUID.randomUUID()).isEmpty());
    }

    @Test
    void elGeneradorEntregaNumerosDistintosYCrecientes() {
        long primero = Long.parseLong(generador.siguiente().valor());
        long segundo = Long.parseLong(generador.siguiente().valor());

        assertTrue(segundo > primero);
        assertNotEquals(primero, segundo);
    }

    @Test
    void laBaseDeDatosNoPermiteDosCuentasConElMismoNumero() {
        NumeroCuenta numero = generador.siguiente();
        repositorio.guardar(Cuenta.abrir(UUID.randomUUID(), TipoCuenta.AHORRO, Moneda.PEN, numero));

        assertThrows(DataIntegrityViolationException.class,
                () -> repositorio.guardar(Cuenta.abrir(UUID.randomUUID(), TipoCuenta.AHORRO, Moneda.PEN, numero)));
    }

    @Test
    void cadaActualizacionIncrementaLaVersion() {
        Cuenta cuenta = nuevaCuenta(UUID.randomUUID());
        repositorio.guardar(cuenta);
        assertNotNull(cuenta.version());
        long primera = cuenta.version();

        cuenta.bloquear("Revisión");
        repositorio.guardar(cuenta);

        assertEquals(primera + 1, cuenta.version());
        Cuenta leida = repositorio.buscarPorId(cuenta.id()).orElseThrow();
        assertEquals(EstadoCuenta.BLOQUEADA, leida.estado());
        assertEquals("Revisión", leida.motivoBloqueo());
    }

    @Test
    void dosActualizacionesConLaMismaVersionProvocanConflicto() {
        Cuenta original = nuevaCuenta(UUID.randomUUID());
        repositorio.guardar(original);
        Cuenta copiaA = repositorio.buscarPorId(original.id()).orElseThrow();
        Cuenta copiaB = repositorio.buscarPorId(original.id()).orElseThrow();

        copiaA.bloquear("Primer cambio");
        repositorio.guardar(copiaA);
        copiaB.bloquear("Segundo cambio");

        assertThrows(ConflictoDeConcurrenciaException.class, () -> repositorio.guardar(copiaB));
        assertEquals("Primer cambio", repositorio.buscarPorId(original.id()).orElseThrow().motivoBloqueo());
    }
}
