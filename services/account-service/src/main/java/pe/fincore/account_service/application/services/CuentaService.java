package pe.fincore.account_service.application.services;

import pe.fincore.account_service.application.exceptions.ClienteNoPuedeAbrirCuentaException;
import pe.fincore.account_service.application.exceptions.CuentaNoEncontradaException;
import pe.fincore.account_service.application.usecases.AbrirCuentaUseCase;
import pe.fincore.account_service.application.usecases.BloquearCuentaUseCase;
import pe.fincore.account_service.application.usecases.ConsultarCuentaUseCase;
import pe.fincore.account_service.application.usecases.DesbloquearCuentaUseCase;
import pe.fincore.account_service.domain.model.Cuenta;
import pe.fincore.account_service.domain.model.NumeroCuenta;
import pe.fincore.account_service.domain.ports.ConsultaDeCliente;
import pe.fincore.account_service.domain.ports.CuentaRepository;
import pe.fincore.account_service.domain.ports.EstadoDelCliente;
import pe.fincore.account_service.domain.ports.GeneradorNumeroCuenta;

import java.util.List;
import java.util.UUID;

public class CuentaService implements AbrirCuentaUseCase, ConsultarCuentaUseCase,
        BloquearCuentaUseCase, DesbloquearCuentaUseCase {

    private final CuentaRepository cuentas;
    private final GeneradorNumeroCuenta generador;
    private final ConsultaDeCliente clientes;

    public CuentaService(CuentaRepository cuentas, GeneradorNumeroCuenta generador, ConsultaDeCliente clientes) {
        this.cuentas = cuentas;
        this.generador = generador;
        this.clientes = clientes;
    }

    @Override
    public Cuenta abrir(ComandoApertura comando) {
        // Primero se revisan los datos propios, para no molestar a customer-service con una solicitud incompleta.
        if (comando.clienteId() == null || comando.tipo() == null || comando.moneda() == null) {
            throw new IllegalArgumentException("El cliente, el tipo de cuenta y la moneda son obligatorios");
        }
        EstadoDelCliente estado = clientes.consultar(comando.clienteId());
        if (estado == EstadoDelCliente.NO_EXISTE) {
            throw new ClienteNoPuedeAbrirCuentaException("El cliente no existe");
        }
        if (estado == EstadoDelCliente.INACTIVO) {
            throw new ClienteNoPuedeAbrirCuentaException("El cliente está inactivo y no puede abrir cuentas");
        }
        NumeroCuenta numero = generador.siguiente();
        Cuenta cuenta = Cuenta.abrir(comando.clienteId(), comando.tipo(), comando.moneda(), numero);
        cuentas.guardar(cuenta);
        return cuenta;
    }

    @Override
    public Cuenta porId(UUID id) {
        return cuentas.buscarPorId(id).orElseThrow(CuentaNoEncontradaException::new);
    }

    @Override
    public Cuenta porNumero(String numero) {
        NumeroCuenta numeroCuenta = new NumeroCuenta(numero);
        return cuentas.buscarPorNumero(numeroCuenta).orElseThrow(CuentaNoEncontradaException::new);
    }

    @Override
    public List<Cuenta> delCliente(UUID clienteId) {
        return cuentas.buscarPorCliente(clienteId);
    }

    @Override
    public Cuenta bloquear(UUID id, String motivo) {
        Cuenta cuenta = porId(id);
        cuenta.bloquear(motivo);
        cuentas.guardar(cuenta);
        return cuenta;
    }

    @Override
    public Cuenta desbloquear(UUID id) {
        Cuenta cuenta = porId(id);
        cuenta.desbloquear();
        cuentas.guardar(cuenta);
        return cuenta;
    }
}
