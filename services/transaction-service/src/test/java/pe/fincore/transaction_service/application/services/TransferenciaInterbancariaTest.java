package pe.fincore.transaction_service.application.services;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import pe.fincore.transaction_service.CamaraDePrueba;
import pe.fincore.transaction_service.CuentasDePrueba;
import pe.fincore.transaction_service.TestcontainersConfiguration;
import pe.fincore.transaction_service.application.usecases.ConsultarUseCase;
import pe.fincore.transaction_service.application.usecases.OperarDineroUseCase;
import pe.fincore.transaction_service.application.usecases.OperarDineroUseCase.ComandoDeposito;
import pe.fincore.transaction_service.application.usecases.OperarDineroUseCase.ResultadoOperacion;
import pe.fincore.transaction_service.application.usecases.OperarInterbancarioUseCase;
import pe.fincore.transaction_service.application.usecases.OperarInterbancarioUseCase.ComandoInterbancario;
import pe.fincore.transaction_service.domain.model.CciDestino;
import pe.fincore.transaction_service.domain.model.ClaveIdempotencia;
import pe.fincore.transaction_service.domain.model.CuentaLedger;
import pe.fincore.transaction_service.domain.model.CuentasCce;
import pe.fincore.transaction_service.domain.model.Dinero;
import pe.fincore.transaction_service.domain.model.EstadoTransferencia;
import pe.fincore.transaction_service.domain.model.Moneda;
import pe.fincore.transaction_service.domain.ports.LedgerRepository;

import java.math.BigDecimal;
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

/** La saga completa contra una base de datos real y una cámara de mentira que la prueba controla. */
@Import({TestcontainersConfiguration.class, CuentasDePrueba.class, CamaraDePrueba.class})
@SpringBootTest
class TransferenciaInterbancariaTest {

    private static final UUID USUARIO = UUID.randomUUID();
    private static final CciDestino CCI = new CciDestino("00200112345678901234");

    @Autowired
    private OperarInterbancarioUseCase interbancaria;
    @Autowired
    private AvanceDeInterbancarias avance;
    @Autowired
    private OperarDineroUseCase operar;
    @Autowired
    private ConsultarUseCase consultar;
    @Autowired
    private LedgerRepository ledger;
    @Autowired
    private JdbcClient jdbc;

    @BeforeEach
    void reiniciar() {
        // Solo interesan las operaciones de ESTA prueba: las de otras pruebas se dan por cerradas.
        jdbc.sql("UPDATE interbancarias SET resuelta = TRUE WHERE NOT resuelta").update();
        CamaraDePrueba.reiniciar();
    }

    private static Dinero soles(String monto) {
        return Dinero.de(monto, Moneda.PEN);
    }

    private ClaveIdempotencia clave() {
        return new ClaveIdempotencia("k-" + UUID.randomUUID());
    }

    private UUID cuentaConSaldo(String monto) {
        UUID cuenta = CuentasDePrueba.registrar(Moneda.PEN);
        operar.depositar(new ComandoDeposito(USUARIO, clave(), cuenta, soles(monto)));
        return cuenta;
    }

    private ResultadoOperacion solicitar(UUID cuenta, String monto) {
        return interbancaria.solicitar(new ComandoInterbancario(USUARIO, clave(), cuenta, CCI, soles(monto)));
    }

    private EstadoTransferencia estado(UUID id) {
        return consultar.transferencia(id).estado();
    }

    private CuentaLedger cuenta(UUID id) {
        return ledger.buscar(id).orElseThrow();
    }

    private Dinero cce() {
        return ledger.buscar(CuentasCce.CCE_PEN).map(CuentaLedger::saldoContable).orElse(Dinero.cero(Moneda.PEN));
    }

    private void adelantar(UUID id) {
        jdbc.sql("UPDATE interbancarias SET proximo_intento_en = now() WHERE transferencia_id = :id")
                .param("id", id).update();
    }

    /** Los dos pasos de la saga: primero se envía la orden y luego se consulta la respuesta. */
    private void avanzarDosPasos(UUID id) {
        avance.procesarPendientes();
        adelantar(id);
        avance.procesarPendientes();
    }

    private long avisos(UUID id) {
        return jdbc.sql("SELECT count(*) FROM outbox WHERE payload ->> 'transferenciaId' = :id")
                .param("id", id.toString()).query(Long.class).single();
    }

    private String tipoDeAviso(UUID id) {
        return jdbc.sql("SELECT tipo_evento FROM outbox WHERE payload ->> 'transferenciaId' = :id")
                .param("id", id.toString()).query(String.class).single();
    }

    @Test
    void solicitarReservaElDineroYDejaLaOperacionEnProceso() {
        UUID ana = cuentaConSaldo("500.00");

        ResultadoOperacion resultado = solicitar(ana, "120.00");

        assertEquals(EstadoTransferencia.EN_PROCESO, resultado.transferencia().estado());
        CuentaLedger libro = cuenta(ana);
        assertEquals(soles("500.00"), libro.saldoContable());
        assertEquals(soles("120.00"), libro.saldoReservado());
        assertEquals(soles("380.00"), libro.saldoDisponible());
        assertEquals(0, avisos(resultado.transferencia().id()));
    }

    @Test
    void sinFondosLaSolicitudQuedaRechazadaYNadaSeReserva() {
        UUID ana = cuentaConSaldo("50.00");

        ResultadoOperacion resultado = solicitar(ana, "60.00");

        assertEquals(EstadoTransferencia.RECHAZADA, resultado.transferencia().estado());
        assertTrue(resultado.transferencia().motivo().contains("Fondos insuficientes"));
        assertEquals(soles("0.00"), cuenta(ana).saldoReservado());
    }

    @Test
    void unCciDeNuestroBancoSeRechazaConUnMensajeClaro() {
        UUID ana = cuentaConSaldo("500.00");
        ComandoInterbancario comando = new ComandoInterbancario(USUARIO, clave(), ana,
                new CciDestino("99900112345678901234"), soles("10.00"));

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> interbancaria.solicitar(comando));

        assertTrue(error.getMessage().contains("transferencia interna"));
    }

    @Test
    void cuandoLaCamaraAceptaElDineroSaleDeLaCuentaYLaOperacionSeCompleta() {
        UUID ana = cuentaConSaldo("500.00");
        Dinero cceAntes = cce();
        UUID id = solicitar(ana, "50.00").transferencia().id();
        CamaraDePrueba.responder(id, "ACEPTADA", null);

        avanzarDosPasos(id);

        assertEquals(EstadoTransferencia.COMPLETADA, estado(id));
        CuentaLedger libro = cuenta(ana);
        assertEquals(soles("450.00"), libro.saldoContable());
        assertEquals(soles("0.00"), libro.saldoReservado());
        assertEquals(cceAntes.sumar(soles("50.00")), cce());
        assertEquals(2, consultar.movimientos(ana, null, 10).size());
    }

    @Test
    void cuandoLaCamaraRechazaSeLiberaLaReservaYSeDevuelveElCupoDelDia() {
        UUID ana = cuentaConSaldo("500.00");
        UUID id = solicitar(ana, "50.00").transferencia().id();
        CamaraDePrueba.responder(id, "RECHAZADA", "Cuenta destino inexistente");

        avanzarDosPasos(id);

        assertEquals(EstadoTransferencia.REVERSADA, estado(id));
        assertTrue(consultar.transferencia(id).motivo().contains("inexistente"));
        CuentaLedger libro = cuenta(ana);
        assertEquals(soles("500.00"), libro.saldoContable());
        assertEquals(soles("0.00"), libro.saldoReservado());
        BigDecimal usadoHoy = jdbc.sql("SELECT monto FROM acumulados_diarios WHERE cuenta_id = :id")
                .param("id", ana).query(BigDecimal.class).single();
        assertEquals(0, usadoHoy.compareTo(BigDecimal.ZERO));
    }

    @Test
    void mientrasLaCamaraNoRespondeLaOperacionSigueEnProcesoConElDineroApartado() {
        UUID ana = cuentaConSaldo("500.00");
        UUID id = solicitar(ana, "50.00").transferencia().id();

        avanzarDosPasos(id);

        assertEquals(EstadoTransferencia.EN_PROCESO, estado(id));
        assertEquals(soles("50.00"), cuenta(ana).saldoReservado());
    }

    @Test
    void repetirLaMismaClaveNoReservaDosVeces() {
        UUID ana = cuentaConSaldo("500.00");
        ComandoInterbancario comando = new ComandoInterbancario(USUARIO, clave(), ana, CCI, soles("50.00"));

        ResultadoOperacion primera = interbancaria.solicitar(comando);
        ResultadoOperacion segunda = interbancaria.solicitar(comando);

        assertFalse(primera.repetida());
        assertTrue(segunda.repetida());
        assertEquals(primera.transferencia().id(), segunda.transferencia().id());
        assertEquals(soles("50.00"), cuenta(ana).saldoReservado());
    }

    @Test
    void siElEnvioFallaElDineroSigueApartadoYSeReintentaHastaCompletar() {
        UUID ana = cuentaConSaldo("500.00");
        UUID id = solicitar(ana, "50.00").transferencia().id();
        CamaraDePrueba.FALLAR_ENVIO.set(true);

        avance.procesarPendientes();

        assertEquals(EstadoTransferencia.EN_PROCESO, estado(id));
        assertEquals(soles("50.00"), cuenta(ana).saldoReservado());
        int intentos = jdbc.sql("SELECT intentos FROM interbancarias WHERE transferencia_id = :id")
                .param("id", id).query(Integer.class).single();
        assertEquals(1, intentos);

        CamaraDePrueba.FALLAR_ENVIO.set(false);
        CamaraDePrueba.responder(id, "ACEPTADA", null);
        adelantar(id);
        avanzarDosPasos(id);

        assertEquals(EstadoTransferencia.COMPLETADA, estado(id));
        assertEquals(soles("450.00"), cuenta(ana).saldoContable());
    }

    @Test
    void laOrdenSeEnviaALaCamaraUnaSolaVezAunqueSeConsulteVariasVeces() {
        UUID ana = cuentaConSaldo("500.00");
        UUID id = solicitar(ana, "50.00").transferencia().id();

        for (int i = 0; i < 4; i++) {
            avance.procesarPendientes();
            adelantar(id);
        }

        assertEquals(1, CamaraDePrueba.ENVIOS.stream().filter(id::equals).count());
    }

    @Test
    void siLaCamaraNoRespondeDentroDelPlazoPasaARevisionSinPerderElDinero() {
        UUID ana = cuentaConSaldo("500.00");
        UUID id = solicitar(ana, "50.00").transferencia().id();
        avance.procesarPendientes();
        jdbc.sql("UPDATE interbancarias SET vence_en = now() - interval '1 minute' WHERE transferencia_id = :id")
                .param("id", id).update();
        adelantar(id);

        avance.procesarPendientes();

        Boolean enRevision = jdbc.sql("SELECT en_revision FROM interbancarias WHERE transferencia_id = :id")
                .param("id", id).query(Boolean.class).single();
        assertTrue(enRevision);
        assertEquals(EstadoTransferencia.EN_PROCESO, estado(id));
        assertEquals(soles("50.00"), cuenta(ana).saldoReservado());
        adelantar(id);
        assertEquals(0, avance.procesarPendientes());
    }

    @Test
    void dosProcesosALaVezNoCierranLaMismaOperacionDosVeces() throws Exception {
        UUID ana = cuentaConSaldo("500.00");
        Dinero cceAntes = cce();
        UUID id = solicitar(ana, "50.00").transferencia().id();
        avance.procesarPendientes();
        CamaraDePrueba.responder(id, "ACEPTADA", null);
        adelantar(id);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch salida = new CountDownLatch(1);
        List<Future<Integer>> futuros = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            futuros.add(pool.submit(() -> {
                salida.await();
                return avance.procesarPendientes();
            }));
        }
        salida.countDown();
        for (Future<Integer> futuro : futuros) {
            futuro.get(60, TimeUnit.SECONDS);
        }
        pool.shutdown();

        assertEquals(EstadoTransferencia.COMPLETADA, estado(id));
        assertEquals(soles("450.00"), cuenta(ana).saldoContable());
        assertEquals(cceAntes.sumar(soles("50.00")), cce());
    }

    @Test
    void alCerrarseLaOperacionQuedaSuAvisoEnLaBandejaDeSalida() {
        UUID ana = cuentaConSaldo("500.00");
        UUID completada = solicitar(ana, "50.00").transferencia().id();
        CamaraDePrueba.responder(completada, "ACEPTADA", null);
        avanzarDosPasos(completada);
        UUID reversada = solicitar(ana, "60.00").transferencia().id();
        CamaraDePrueba.responder(reversada, "RECHAZADA", "Cuenta destino inexistente");
        avanzarDosPasos(reversada);

        assertEquals("OPERACION_COMPLETADA", tipoDeAviso(completada));
        assertEquals("OPERACION_REVERSADA", tipoDeAviso(reversada));
    }
}
