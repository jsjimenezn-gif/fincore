package pe.fincore.transaction_service.application.services;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import pe.fincore.transaction_service.CuentasDePrueba;
import pe.fincore.transaction_service.TestcontainersConfiguration;
import pe.fincore.transaction_service.application.exceptions.CotizacionNoEncontradaException;
import pe.fincore.transaction_service.application.exceptions.OperacionRechazadaException;
import pe.fincore.transaction_service.application.usecases.CambiarMonedaUseCase;
import pe.fincore.transaction_service.application.usecases.CambiarMonedaUseCase.ComandoConversion;
import pe.fincore.transaction_service.application.usecases.CambiarMonedaUseCase.ComandoCotizacion;
import pe.fincore.transaction_service.application.usecases.CambiarMonedaUseCase.ResultadoConversion;
import pe.fincore.transaction_service.application.usecases.ConsultarUseCase;
import pe.fincore.transaction_service.application.usecases.OperarDineroUseCase;
import pe.fincore.transaction_service.application.usecases.OperarDineroUseCase.ComandoDeposito;
import pe.fincore.transaction_service.domain.model.ClaveIdempotencia;
import pe.fincore.transaction_service.domain.model.Cotizacion;
import pe.fincore.transaction_service.domain.model.CuentasPuente;
import pe.fincore.transaction_service.domain.model.Dinero;
import pe.fincore.transaction_service.domain.model.EstadoTransferencia;
import pe.fincore.transaction_service.domain.model.Moneda;
import pe.fincore.transaction_service.domain.model.TipoCuenta;
import pe.fincore.transaction_service.domain.ports.LedgerRepository;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Con una base de datos PostgreSQL real: aquí se demuestra que cada moneda cuadra y que una cotización se usa una vez. */
@Import({TestcontainersConfiguration.class, CuentasDePrueba.class})
@SpringBootTest
class ConversionDeMonedaTest {

    private static final UUID USUARIO = UUID.randomUUID();

    @Autowired
    private CambiarMonedaUseCase cambiar;
    @Autowired
    private OperarDineroUseCase operar;
    @Autowired
    private ConsultarUseCase consultar;
    @Autowired
    private LedgerRepository ledger;
    @Autowired
    private JdbcClient jdbc;

    private static Dinero soles(String monto) {
        return Dinero.de(monto, Moneda.PEN);
    }

    private static Dinero dolares(String monto) {
        return Dinero.de(monto, Moneda.USD);
    }

    private ClaveIdempotencia clave() {
        return new ClaveIdempotencia("k-" + UUID.randomUUID());
    }

    private UUID cuentaSoles(UUID cliente) {
        return CuentasDePrueba.registrarDeCliente(cliente, Moneda.PEN, TipoCuenta.AHORRO);
    }

    private UUID cuentaDolares(UUID cliente) {
        return CuentasDePrueba.registrarDeCliente(cliente, Moneda.USD, TipoCuenta.AHORRO);
    }

    private void depositar(UUID cuenta, Dinero monto) {
        operar.depositar(new ComandoDeposito(USUARIO, clave(), cuenta, monto));
    }

    private Cotizacion cotizar(Dinero monto, Moneda destino) {
        return cambiar.cotizar(new ComandoCotizacion(USUARIO, monto, destino));
    }

    private ResultadoConversion convertir(UUID origen, UUID destino, Cotizacion cotizacion) {
        return cambiar.convertir(new ComandoConversion(USUARIO, clave(), origen, destino, cotizacion.id()));
    }

    private Dinero disponible(UUID cuenta) {
        return consultar.saldo(cuenta).disponible();
    }

    private Dinero puente(Moneda moneda) {
        return ledger.buscar(CuentasPuente.de(moneda)).orElseThrow().saldoContable();
    }

    @Test
    void cotizarPesosADolaresUsaElPrecioDeVentaYVenceEnUnMinuto() {
        Cotizacion cotizacion = cotizar(soles("376.50"), Moneda.USD);

        assertEquals(dolares("100.00"), cotizacion.destino());
        assertEquals(new BigDecimal("3.7650"), cotizacion.tasa());
        long segundos = Duration.between(Instant.now(), cotizacion.expiraEn()).getSeconds();
        assertTrue(segundos >= 50 && segundos <= 60);
    }

    @Test
    void cotizarDolaresAPesosUsaElPrecioDeCompra() {
        Cotizacion cotizacion = cotizar(dolares("100.00"), Moneda.PEN);

        assertEquals(soles("373.50"), cotizacion.destino());
        assertEquals(new BigDecimal("3.7350"), cotizacion.tasa());
    }

    @Test
    void convertirPesosADolaresMueveLosCuatroAsientosYCadaMonedaCuadra() {
        UUID cliente = UUID.randomUUID();
        UUID pen = cuentaSoles(cliente);
        UUID usd = cuentaDolares(cliente);
        depositar(pen, soles("1000.00"));
        Dinero puentePenAntes = puente(Moneda.PEN);
        Dinero puenteUsdAntes = puente(Moneda.USD);
        Cotizacion cotizacion = cotizar(soles("376.50"), Moneda.USD);

        ResultadoConversion resultado = convertir(pen, usd, cotizacion);

        assertEquals(EstadoTransferencia.COMPLETADA, resultado.transferencia().estado());
        assertFalse(resultado.repetida());
        assertEquals(soles("623.50"), disponible(pen));
        assertEquals(dolares("100.00"), disponible(usd));
        // Soles: lo que sale del cliente entra en la puente. Dólares: lo que sale de la puente entra en el cliente.
        assertEquals(puentePenAntes.sumar(soles("376.50")), puente(Moneda.PEN));
        assertEquals(puenteUsdAntes.restar(dolares("100.00")), puente(Moneda.USD));
        assertEquals(2, consultar.movimientos(pen, null, 10).size());
        assertEquals(1, consultar.movimientos(usd, null, 10).size());
    }

    @Test
    void convertirDolaresAPesosTambienFunciona() {
        UUID cliente = UUID.randomUUID();
        UUID pen = cuentaSoles(cliente);
        UUID usd = cuentaDolares(cliente);
        depositar(usd, dolares("200.00"));
        Dinero puentePenAntes = puente(Moneda.PEN);
        Dinero puenteUsdAntes = puente(Moneda.USD);
        Cotizacion cotizacion = cotizar(dolares("100.00"), Moneda.PEN);

        ResultadoConversion resultado = convertir(usd, pen, cotizacion);

        assertEquals(EstadoTransferencia.COMPLETADA, resultado.transferencia().estado());
        assertEquals(dolares("100.00"), disponible(usd));
        assertEquals(soles("373.50"), disponible(pen));
        assertEquals(puenteUsdAntes.sumar(dolares("100.00")), puente(Moneda.USD));
        assertEquals(puentePenAntes.restar(soles("373.50")), puente(Moneda.PEN));
    }

    @Test
    void sinFondosLaConversionQuedaRechazadaYLaCotizacionSigueSirviendo() {
        UUID cliente = UUID.randomUUID();
        UUID pen = cuentaSoles(cliente);
        UUID usd = cuentaDolares(cliente);
        depositar(pen, soles("100.00"));
        Cotizacion cotizacion = cotizar(soles("376.50"), Moneda.USD);

        ResultadoConversion rechazada = convertir(pen, usd, cotizacion);

        assertEquals(EstadoTransferencia.RECHAZADA, rechazada.transferencia().estado());
        assertTrue(rechazada.transferencia().motivo().contains("Fondos insuficientes"));
        assertEquals(soles("100.00"), disponible(pen));
        assertEquals(dolares("0.00"), disponible(usd));

        depositar(pen, soles("400.00"));
        ResultadoConversion exitosa = convertir(pen, usd, cotizacion);

        assertEquals(EstadoTransferencia.COMPLETADA, exitosa.transferencia().estado());
        assertEquals(dolares("100.00"), disponible(usd));
    }

    @Test
    void unaCotizacionVencidaSeRechaza() {
        UUID cliente = UUID.randomUUID();
        UUID pen = cuentaSoles(cliente);
        UUID usd = cuentaDolares(cliente);
        depositar(pen, soles("1000.00"));
        Cotizacion cotizacion = cotizar(soles("376.50"), Moneda.USD);
        jdbc.sql("UPDATE cotizaciones SET expira_en = now() - interval '1 second' WHERE id = :id")
                .param("id", cotizacion.id()).update();

        ResultadoConversion resultado = convertir(pen, usd, cotizacion);

        assertEquals(EstadoTransferencia.RECHAZADA, resultado.transferencia().estado());
        assertTrue(resultado.transferencia().motivo().contains("venció"));
        assertEquals(soles("1000.00"), disponible(pen));
    }

    @Test
    void unaCotizacionSoloSePuedeUsarUnaVez() {
        UUID cliente = UUID.randomUUID();
        UUID pen = cuentaSoles(cliente);
        UUID usd = cuentaDolares(cliente);
        depositar(pen, soles("1000.00"));
        Cotizacion cotizacion = cotizar(soles("376.50"), Moneda.USD);

        ResultadoConversion primera = convertir(pen, usd, cotizacion);
        ResultadoConversion segunda = convertir(pen, usd, cotizacion);

        assertEquals(EstadoTransferencia.COMPLETADA, primera.transferencia().estado());
        assertEquals(EstadoTransferencia.RECHAZADA, segunda.transferencia().estado());
        assertTrue(segunda.transferencia().motivo().contains("ya fue utilizada"));
        assertEquals(soles("623.50"), disponible(pen));
        assertEquals(dolares("100.00"), disponible(usd));
    }

    @Test
    void repetirLaMismaClaveNoConvierteDosVeces() {
        UUID cliente = UUID.randomUUID();
        UUID pen = cuentaSoles(cliente);
        UUID usd = cuentaDolares(cliente);
        depositar(pen, soles("1000.00"));
        Cotizacion cotizacion = cotizar(soles("376.50"), Moneda.USD);
        ComandoConversion comando = new ComandoConversion(USUARIO, clave(), pen, usd, cotizacion.id());

        ResultadoConversion primera = cambiar.convertir(comando);
        ResultadoConversion segunda = cambiar.convertir(comando);

        assertFalse(primera.repetida());
        assertTrue(segunda.repetida());
        assertEquals(primera.transferencia().id(), segunda.transferencia().id());
        assertEquals(dolares("100.00"), disponible(usd));
    }

    @Test
    void lasCuentasDeDistintoClienteSeRechazan() {
        UUID pen = cuentaSoles(UUID.randomUUID());
        UUID usd = cuentaDolares(UUID.randomUUID());
        depositar(pen, soles("1000.00"));
        Cotizacion cotizacion = cotizar(soles("376.50"), Moneda.USD);

        assertThrows(OperacionRechazadaException.class, () -> convertir(pen, usd, cotizacion));
    }

    @Test
    void lasMonedasDeLasCuentasDebenCoincidirConLaCotizacion() {
        UUID cliente = UUID.randomUUID();
        UUID pen1 = cuentaSoles(cliente);
        UUID pen2 = cuentaSoles(cliente);
        Cotizacion cotizacion = cotizar(soles("376.50"), Moneda.USD);

        assertThrows(OperacionRechazadaException.class, () -> convertir(pen1, pen2, cotizacion));
    }

    @Test
    void laCotizacionDeOtroUsuarioSeRechaza() {
        UUID cliente = UUID.randomUUID();
        UUID pen = cuentaSoles(cliente);
        UUID usd = cuentaDolares(cliente);
        Cotizacion deOtro = cambiar.cotizar(new ComandoCotizacion(UUID.randomUUID(), soles("376.50"), Moneda.USD));

        assertThrows(OperacionRechazadaException.class, () -> convertir(pen, usd, deOtro));
    }

    @Test
    void unaCotizacionQueNoExisteLanzaNoEncontrada() {
        UUID cliente = UUID.randomUUID();
        ComandoConversion comando = new ComandoConversion(USUARIO, clave(), cuentaSoles(cliente), cuentaDolares(cliente),
                UUID.randomUUID());

        assertThrows(CotizacionNoEncontradaException.class, () -> cambiar.convertir(comando));
    }

    @Test
    void siElBancoNoTieneDolaresLaConversionSeRechazaPorLiquidez() {
        UUID cliente = UUID.randomUUID();
        UUID pen = cuentaSoles(cliente);
        UUID usd = cuentaDolares(cliente);
        depositar(pen, soles("1000.00"));
        Cotizacion cotizacion = cotizar(soles("376.50"), Moneda.USD);
        Dinero original = puente(Moneda.USD);
        jdbc.sql("UPDATE cuentas_ledger SET saldo_contable = 10.00 WHERE cuenta_id = :id")
                .param("id", CuentasPuente.PUENTE_USD).update();
        try {
            ResultadoConversion resultado = convertir(pen, usd, cotizacion);

            assertEquals(EstadoTransferencia.RECHAZADA, resultado.transferencia().estado());
            assertTrue(resultado.transferencia().motivo().contains("liquidez"));
            assertEquals(soles("1000.00"), disponible(pen));
        } finally {
            jdbc.sql("UPDATE cuentas_ledger SET saldo_contable = :saldo WHERE cuenta_id = :id")
                    .param("saldo", original.monto()).param("id", CuentasPuente.PUENTE_USD).update();
        }
    }

    @Test
    void dosConversionesALaVezConLaMismaCotizacionSoloDejanPasarUna() throws Exception {
        UUID cliente = UUID.randomUUID();
        UUID pen = cuentaSoles(cliente);
        UUID usd = cuentaDolares(cliente);
        depositar(pen, soles("1000.00"));
        Cotizacion cotizacion = cotizar(soles("376.50"), Moneda.USD);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch salida = new CountDownLatch(1);
        List<Future<ResultadoConversion>> futuros = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            futuros.add(pool.submit(() -> {
                salida.await();
                return convertir(pen, usd, cotizacion);
            }));
        }
        salida.countDown();

        long completadas = 0;
        long rechazadas = 0;
        for (Future<ResultadoConversion> futuro : futuros) {
            EstadoTransferencia estado = futuro.get(60, TimeUnit.SECONDS).transferencia().estado();
            if (estado == EstadoTransferencia.COMPLETADA) {
                completadas++;
            } else if (estado == EstadoTransferencia.RECHAZADA) {
                rechazadas++;
            }
        }
        pool.shutdown();

        assertEquals(1, completadas);
        assertEquals(1, rechazadas);
        assertEquals(soles("623.50"), disponible(pen));
        assertEquals(dolares("100.00"), disponible(usd));
    }
}
