package pe.fincore.account_service.application.services;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import pe.fincore.account_service.application.exceptions.ClienteNoPuedeAbrirCuentaException;
import pe.fincore.account_service.application.exceptions.CuentaNoEncontradaException;
import pe.fincore.account_service.application.usecases.AbrirCuentaUseCase.ComandoApertura;
import pe.fincore.account_service.domain.model.Cuenta;
import pe.fincore.account_service.domain.model.EstadoCuenta;
import pe.fincore.account_service.domain.model.Moneda;
import pe.fincore.account_service.domain.model.NumeroCuenta;
import pe.fincore.account_service.domain.model.TipoCuenta;
import pe.fincore.account_service.domain.ports.ConsultaDeCliente;
import pe.fincore.account_service.domain.ports.CuentaRepository;
import pe.fincore.account_service.domain.ports.EstadoDelCliente;
import pe.fincore.account_service.domain.ports.GeneradorNumeroCuenta;
import pe.fincore.account_service.domain.ports.VerificacionDeClienteNoDisponibleException;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class CuentaServiceTest {

    private static final UUID CLIENTE = UUID.randomUUID();

    private CuentaRepository cuentas;
    private GeneradorNumeroCuenta generador;
    private ConsultaDeCliente clientes;
    private CuentaService servicio;

    @BeforeEach
    void preparar() {
        cuentas = mock(CuentaRepository.class);
        generador = mock(GeneradorNumeroCuenta.class);
        clientes = mock(ConsultaDeCliente.class);
        servicio = new CuentaService(cuentas, generador, clientes);
    }

    private ComandoApertura comandoValido() {
        return new ComandoApertura(CLIENTE, TipoCuenta.AHORRO, Moneda.PEN);
    }

    private Cuenta cuentaExistente() {
        return Cuenta.abrir(CLIENTE, TipoCuenta.AHORRO, Moneda.PEN, NumeroCuenta.desdeSecuencia(9));
    }

    @Test
    void abrirGuardaUnaCuentaActivaConElSiguienteNumero() {
        when(clientes.consultar(CLIENTE)).thenReturn(EstadoDelCliente.ACTIVO);
        when(generador.siguiente()).thenReturn(NumeroCuenta.desdeSecuencia(15));

        Cuenta cuenta = servicio.abrir(comandoValido());

        assertEquals(EstadoCuenta.ACTIVA, cuenta.estado());
        assertEquals("000000000015", cuenta.numero().valor());
        verify(cuentas).guardar(cuenta);
    }

    @Test
    void abrirParaUnClienteInactivoLanzaYNoGeneraNumeroNiGuarda() {
        when(clientes.consultar(CLIENTE)).thenReturn(EstadoDelCliente.INACTIVO);

        assertThrows(ClienteNoPuedeAbrirCuentaException.class, () -> servicio.abrir(comandoValido()));

        verifyNoInteractions(generador);
        verify(cuentas, never()).guardar(any());
    }

    @Test
    void abrirParaUnClienteInexistenteLanzaYNoGuarda() {
        when(clientes.consultar(CLIENTE)).thenReturn(EstadoDelCliente.NO_EXISTE);

        assertThrows(ClienteNoPuedeAbrirCuentaException.class, () -> servicio.abrir(comandoValido()));

        verify(cuentas, never()).guardar(any());
    }

    @Test
    void siNoSePuedeVerificarAlClienteNoSeAbreLaCuenta() {
        when(clientes.consultar(CLIENTE)).thenThrow(new VerificacionDeClienteNoDisponibleException(new RuntimeException()));

        assertThrows(VerificacionDeClienteNoDisponibleException.class, () -> servicio.abrir(comandoValido()));

        verifyNoInteractions(generador);
        verify(cuentas, never()).guardar(any());
    }

    @Test
    void abrirConDatosIncompletosNiSiquieraConsultaAlCliente() {
        ComandoApertura sinMoneda = new ComandoApertura(CLIENTE, TipoCuenta.AHORRO, null);

        assertThrows(IllegalArgumentException.class, () -> servicio.abrir(sinMoneda));

        verifyNoInteractions(clientes);
    }

    @Test
    void consultarPorUnIdInexistenteLanzaNoEncontrada() {
        UUID id = UUID.randomUUID();
        when(cuentas.buscarPorId(id)).thenReturn(Optional.empty());

        assertThrows(CuentaNoEncontradaException.class, () -> servicio.porId(id));
    }

    @Test
    void consultarPorUnNumeroInexistenteLanzaNoEncontrada() {
        when(cuentas.buscarPorNumero(new NumeroCuenta("000000000123"))).thenReturn(Optional.empty());

        assertThrows(CuentaNoEncontradaException.class, () -> servicio.porNumero("000000000123"));
    }

    @Test
    void bloquearGuardaLaCuentaBloqueadaConSuMotivo() {
        Cuenta cuenta = cuentaExistente();
        when(cuentas.buscarPorId(cuenta.id())).thenReturn(Optional.of(cuenta));

        Cuenta resultado = servicio.bloquear(cuenta.id(), "Revisión interna");

        assertEquals(EstadoCuenta.BLOQUEADA, resultado.estado());
        assertEquals("Revisión interna", resultado.motivoBloqueo());
        verify(cuentas).guardar(cuenta);
    }

    @Test
    void desbloquearGuardaLaCuentaActiva() {
        Cuenta cuenta = cuentaExistente();
        cuenta.bloquear("Revisión");
        when(cuentas.buscarPorId(cuenta.id())).thenReturn(Optional.of(cuenta));

        Cuenta resultado = servicio.desbloquear(cuenta.id());

        assertEquals(EstadoCuenta.ACTIVA, resultado.estado());
        verify(cuentas).guardar(cuenta);
    }

    @Test
    void bloquearUnaCuentaInexistenteLanzaNoEncontrada() {
        UUID id = UUID.randomUUID();
        when(cuentas.buscarPorId(id)).thenReturn(Optional.empty());

        assertThrows(CuentaNoEncontradaException.class, () -> servicio.bloquear(id, "Motivo"));

        verify(cuentas, never()).guardar(any());
    }
}
