package pe.fincore.transaction_service.application.services;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.context.annotation.Import;
import pe.fincore.transaction_service.CuentasDePrueba;
import pe.fincore.transaction_service.TestcontainersConfiguration;
import pe.fincore.transaction_service.application.exceptions.ClaveReutilizadaException;
import pe.fincore.transaction_service.application.exceptions.CuentaNoEncontradaException;
import pe.fincore.transaction_service.application.exceptions.OperacionRechazadaException;
import pe.fincore.transaction_service.application.usecases.ConsultarUseCase;
import pe.fincore.transaction_service.application.usecases.OperarDineroUseCase;
import pe.fincore.transaction_service.application.usecases.OperarDineroUseCase.ComandoDeposito;
import pe.fincore.transaction_service.application.usecases.OperarDineroUseCase.ComandoRetiro;
import pe.fincore.transaction_service.application.usecases.OperarDineroUseCase.ComandoTransferencia;
import pe.fincore.transaction_service.application.usecases.OperarDineroUseCase.ResultadoOperacion;
import pe.fincore.transaction_service.domain.model.CajaDelBanco;
import pe.fincore.transaction_service.domain.model.ClaveIdempotencia;
import pe.fincore.transaction_service.domain.model.Dinero;
import pe.fincore.transaction_service.domain.model.EstadoTransferencia;
import pe.fincore.transaction_service.domain.model.Moneda;
import pe.fincore.transaction_service.domain.model.Movimiento;
import pe.fincore.transaction_service.domain.model.TipoAsiento;
import pe.fincore.transaction_service.domain.model.TipoCuenta;
import pe.fincore.transaction_service.domain.ports.LedgerRepository;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pruebas con una base de datos PostgreSQL REAL: aquí se demuestra que el dinero no se pierde ni se duplica. */
@Import({TestcontainersConfiguration.class, CuentasDePrueba.class})
@SpringBootTest
class OperacionesDeDineroTest {

    private static final UUID USUARIO = UUID.randomUUID();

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

    private ClaveIdempotencia clave() {
        return new ClaveIdempotencia("k-" + UUID.randomUUID());
    }

    private UUID cuenta() {
        return CuentasDePrueba.registrar(Moneda.PEN);
    }

    private ResultadoOperacion depositar(UUID cuenta, String monto) {
        return operar.depositar(new ComandoDeposito(USUARIO, clave(), cuenta, soles(monto)));
    }

    private ResultadoOperacion retirar(UUID cuenta, String monto) {
        return operar.retirar(new ComandoRetiro(USUARIO, clave(), cuenta, soles(monto)));
    }

    private ResultadoOperacion transferir(UUID origen, UUID destino, String monto) {
        return operar.transferir(new ComandoTransferencia(USUARIO, clave(), origen, destino, soles(monto)));
    }

    private Dinero disponible(UUID cuenta) {
        return consultar.saldo(cuenta).disponible();
    }

    private Dinero caja() {
        return ledger.buscar(CajaDelBanco.CAJA_PEN).orElseThrow().saldoContable();
    }

    private List<ResultadoOperacion> enParalelo(int hilos, Callable<ResultadoOperacion> tarea) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(hilos);
        CountDownLatch salida = new CountDownLatch(1);
        List<Future<ResultadoOperacion>> futuros = new ArrayList<>();
        for (int i = 0; i < hilos; i++) {
            futuros.add(pool.submit(() -> {
                salida.await();
                return tarea.call();
            }));
        }
        salida.countDown();
        List<ResultadoOperacion> resultados = new ArrayList<>();
        for (Future<ResultadoOperacion> futuro : futuros) {
            resultados.add(futuro.get(60, TimeUnit.SECONDS));
        }
        pool.shutdown();
        return resultados;
    }

    @Test
    void unDepositoAcreditaALaCuentaYSubeLaCaja() {
        UUID ana = cuenta();
        Dinero cajaAntes = caja();

        ResultadoOperacion resultado = depositar(ana, "500.00");

        assertEquals(EstadoTransferencia.COMPLETADA, resultado.transferencia().estado());
        assertFalse(resultado.repetida());
        assertEquals(soles("500.00"), disponible(ana));
        assertEquals(cajaAntes.sumar(soles("500.00")), caja());
    }

    @Test
    void unRetiroDebitaALaCuentaYBajaLaCaja() {
        UUID ana = cuenta();
        depositar(ana, "500.00");
        Dinero cajaAntes = caja();

        ResultadoOperacion resultado = retirar(ana, "200.00");

        assertEquals(EstadoTransferencia.COMPLETADA, resultado.transferencia().estado());
        assertEquals(soles("300.00"), disponible(ana));
        assertEquals(cajaAntes.restar(soles("200.00")), caja());
    }

    @Test
    void unaTransferenciaMueveElDineroEntreDosCuentas() {
        UUID ana = cuenta();
        UUID luis = cuenta();
        depositar(ana, "500.00");

        ResultadoOperacion resultado = transferir(ana, luis, "120.00");

        assertEquals(EstadoTransferencia.COMPLETADA, resultado.transferencia().estado());
        assertEquals(soles("380.00"), disponible(ana));
        assertEquals(soles("120.00"), disponible(luis));
    }

    @Test
    void sinFondosLaOperacionQuedaRechazadaYNingunaCuentaCambia() {
        UUID ana = cuenta();
        UUID luis = cuenta();
        depositar(ana, "50.00");

        ResultadoOperacion resultado = transferir(ana, luis, "60.00");

        assertEquals(EstadoTransferencia.RECHAZADA, resultado.transferencia().estado());
        assertTrue(resultado.transferencia().motivo().contains("Fondos insuficientes"));
        assertEquals(soles("50.00"), disponible(ana));
        assertEquals(soles("0.00"), disponible(luis));
    }

    @Test
    void elLimitePorOperacionRechazaMontosGrandes() {
        UUID ana = cuenta();
        depositar(ana, "6000.00");

        ResultadoOperacion resultado = transferir(ana, cuenta(), "5000.01");

        assertEquals(EstadoTransferencia.RECHAZADA, resultado.transferencia().estado());
        assertTrue(resultado.transferencia().motivo().contains("por operación"));
        assertEquals(soles("6000.00"), disponible(ana));
    }

    @Test
    void elLimiteDiarioSeAcumulaEntreOperaciones() {
        UUID ana = cuenta();
        UUID luis = cuenta();
        depositar(ana, "30000.00");
        for (int i = 0; i < 4; i++) {
            assertEquals(EstadoTransferencia.COMPLETADA, transferir(ana, luis, "5000.00").transferencia().estado());
        }

        ResultadoOperacion resultado = transferir(ana, luis, "1.00");

        assertEquals(EstadoTransferencia.RECHAZADA, resultado.transferencia().estado());
        assertTrue(resultado.transferencia().motivo().contains("diario"));
        assertEquals(soles("10000.00"), disponible(ana));
    }

    @Test
    void repetirLaMismaClaveNoMueveElDineroDosVeces() {
        UUID ana = cuenta();
        ComandoDeposito comando = new ComandoDeposito(USUARIO, clave(), ana, soles("100.00"));

        ResultadoOperacion primera = operar.depositar(comando);
        ResultadoOperacion segunda = operar.depositar(comando);

        assertFalse(primera.repetida());
        assertTrue(segunda.repetida());
        assertEquals(primera.transferencia().id(), segunda.transferencia().id());
        assertEquals(soles("100.00"), disponible(ana));
    }

    @Test
    void reutilizarLaClaveConOtroMontoLanzaUnError() {
        UUID ana = cuenta();
        ClaveIdempotencia clave = clave();
        operar.depositar(new ComandoDeposito(USUARIO, clave, ana, soles("100.00")));

        assertThrows(ClaveReutilizadaException.class,
                () -> operar.depositar(new ComandoDeposito(USUARIO, clave, ana, soles("200.00"))));

        assertEquals(soles("100.00"), disponible(ana));
    }

    @Test
    void unaCuentaQueNoExisteLanzaNoEncontrada() {
        assertThrows(CuentaNoEncontradaException.class, () -> transferir(UUID.randomUUID(), UUID.randomUUID(), "10.00"));
    }

    @Test
    void unaCuentaBloqueadaRechazaLaOperacionYNadaCambia() {
        UUID ana = cuenta();
        UUID bloqueada = CuentasDePrueba.registrar(Moneda.PEN, TipoCuenta.AHORRO, false);
        depositar(ana, "100.00");

        assertThrows(OperacionRechazadaException.class, () -> transferir(ana, bloqueada, "10.00"));

        assertEquals(soles("100.00"), disponible(ana));
    }

    @Test
    void unaMonedaDistintaALaDeLaCuentaSeRechaza() {
        UUID enDolares = CuentasDePrueba.registrar(Moneda.USD);

        assertThrows(OperacionRechazadaException.class, () -> depositar(enDolares, "10.00"));
    }

    @Test
    void dosTransferenciasDe80ConSaldo100SoloDejanPasarUna() throws Exception {
        UUID ana = cuenta();
        UUID luis = cuenta();
        depositar(ana, "100.00");

        List<ResultadoOperacion> resultados = enParalelo(2, () -> transferir(ana, luis, "80.00"));

        long completadas = resultados.stream().filter(r -> r.transferencia().estado() == EstadoTransferencia.COMPLETADA).count();
        long rechazadas = resultados.stream().filter(r -> r.transferencia().estado() == EstadoTransferencia.RECHAZADA).count();
        assertEquals(1, completadas);
        assertEquals(1, rechazadas);
        assertEquals(soles("20.00"), disponible(ana));
        assertEquals(soles("80.00"), disponible(luis));
    }

    @Test
    void seisIntentosIgualesALaVezMuevenElDineroUnaSolaVez() throws Exception {
        UUID ana = cuenta();
        ComandoDeposito comando = new ComandoDeposito(USUARIO, clave(), ana, soles("100.00"));

        List<ResultadoOperacion> resultados = enParalelo(6, () -> operar.depositar(comando));

        Set<UUID> identificadores = new HashSet<>();
        resultados.forEach(r -> identificadores.add(r.transferencia().id()));
        assertEquals(1, identificadores.size());
        assertEquals(1, resultados.stream().filter(r -> !r.repetida()).count());
        assertEquals(soles("100.00"), disponible(ana));
    }

    @Test
    void transferenciasCruzadasALaVezNoSeBloqueanEntreSi() throws Exception {
        UUID a = cuenta();
        UUID b = cuenta();
        depositar(a, "1000.00");
        depositar(b, "1000.00");
        ExecutorService pool = Executors.newFixedThreadPool(8);
        List<Future<ResultadoOperacion>> futuros = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            futuros.add(pool.submit(() -> transferir(a, b, "1.00")));
            futuros.add(pool.submit(() -> transferir(b, a, "1.00")));
        }

        for (Future<ResultadoOperacion> futuro : futuros) {
            assertEquals(EstadoTransferencia.COMPLETADA, futuro.get(120, TimeUnit.SECONDS).transferencia().estado());
        }
        pool.shutdown();

        assertEquals(soles("2000.00"), disponible(a).sumar(disponible(b)));
    }

    @Test
    void elSaldoSiempreEsLaSumaDeSusMovimientos() {
        UUID ana = cuenta();
        UUID luis = cuenta();
        depositar(ana, "300.00");
        transferir(ana, luis, "50.00");
        retirar(ana, "100.00");

        List<Movimiento> movimientos = consultar.movimientos(ana, null, 100);
        BigDecimal neto = movimientos.stream()
                .map(m -> m.tipo() == TipoAsiento.CREDITO ? m.monto().monto() : m.monto().monto().negate())
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        assertEquals(3, movimientos.size());
        assertEquals(0, neto.compareTo(disponible(ana).monto()));
        assertEquals(soles("150.00"), disponible(ana));
    }

    @Test
    void elHistorialSePaginaPorCursorSinRepetirMovimientos() {
        UUID ana = cuenta();
        for (int i = 0; i < 5; i++) {
            depositar(ana, "1.00");
        }

        List<Movimiento> primera = consultar.movimientos(ana, null, 2);
        List<Movimiento> segunda = consultar.movimientos(ana, primera.get(1).id(), 2);

        assertEquals(2, primera.size());
        assertEquals(2, segunda.size());
        assertTrue(primera.get(0).id() > primera.get(1).id());
        assertTrue(primera.get(1).id() > segunda.get(0).id());
    }

    @Test
    void unaCuentaSinMovimientosTieneSaldoCero() {
        assertEquals(soles("0.00"), disponible(cuenta()));
    }

    private long avisos(UUID transferenciaId) {
        return jdbc.sql("SELECT count(*) FROM outbox WHERE payload ->> 'transferenciaId' = :id")
                .param("id", transferenciaId.toString()).query(Long.class).single();
    }

    private String tipoDeAviso(UUID transferenciaId) {
        return jdbc.sql("SELECT tipo_evento FROM outbox WHERE payload ->> 'transferenciaId' = :id")
                .param("id", transferenciaId.toString()).query(String.class).single();
    }

    @Test
    void unaOperacionCompletadaDejaUnAvisoPendienteEnLaBandejaDeSalida() {
        ResultadoOperacion resultado = depositar(cuenta(), "100.00");

        UUID id = resultado.transferencia().id();
        assertEquals(1, avisos(id));
        assertEquals("OPERACION_COMPLETADA", tipoDeAviso(id));
    }

    @Test
    void unaOperacionRechazadaTambienDejaSuAviso() {
        UUID ana = cuenta();
        depositar(ana, "10.00");

        ResultadoOperacion resultado = transferir(ana, cuenta(), "99.00");

        assertEquals(EstadoTransferencia.RECHAZADA, resultado.transferencia().estado());
        assertEquals("OPERACION_RECHAZADA", tipoDeAviso(resultado.transferencia().id()));
    }

    @Test
    void repetirLaMismaClaveNoGeneraOtroAviso() {
        ComandoDeposito comando = new ComandoDeposito(USUARIO, clave(), cuenta(), soles("50.00"));

        ResultadoOperacion primera = operar.depositar(comando);
        operar.depositar(comando);

        assertEquals(1, avisos(primera.transferencia().id()));
    }
}
