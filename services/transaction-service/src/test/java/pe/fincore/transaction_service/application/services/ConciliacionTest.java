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
import pe.fincore.transaction_service.application.usecases.ConciliarUseCase;
import pe.fincore.transaction_service.application.usecases.OperarDineroUseCase;
import pe.fincore.transaction_service.application.usecases.OperarDineroUseCase.ComandoDeposito;
import pe.fincore.transaction_service.application.usecases.OperarInterbancarioUseCase;
import pe.fincore.transaction_service.application.usecases.OperarInterbancarioUseCase.ComandoInterbancario;
import pe.fincore.transaction_service.domain.model.CciDestino;
import pe.fincore.transaction_service.domain.model.ClaveIdempotencia;
import pe.fincore.transaction_service.domain.model.Dinero;
import pe.fincore.transaction_service.domain.model.Moneda;
import pe.fincore.transaction_service.domain.model.RegistroRemoto;
import pe.fincore.transaction_service.domain.model.ReporteDeConciliacion;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Import({TestcontainersConfiguration.class, CuentasDePrueba.class, CamaraDePrueba.class})
@SpringBootTest
class ConciliacionTest {

    private static final UUID USUARIO = UUID.randomUUID();
    private static final CciDestino CCI = new CciDestino("00200112345678901234");

    @Autowired
    private ConciliarUseCase conciliar;
    @Autowired
    private OperarInterbancarioUseCase interbancaria;
    @Autowired
    private OperarDineroUseCase operar;
    @Autowired
    private AvanceDeInterbancarias avance;
    @Autowired
    private JdbcClient jdbc;

    private final LocalDate hoy = LocalDate.now(ZoneId.of("America/Lima"));

    @BeforeEach
    void reiniciar() {
        // Las operaciones de otras pruebas se «mueven» a una fecha antigua para que no mezclen el reporte de hoy.
        jdbc.sql("UPDATE interbancarias SET fecha_solicitud = DATE '2000-01-01', resuelta = TRUE WHERE fecha_solicitud <> DATE '2000-01-01'").update();
        CamaraDePrueba.reiniciar();
    }

    private static Dinero soles(String monto) {
        return Dinero.de(monto, Moneda.PEN);
    }

    private ClaveIdempotencia clave() {
        return new ClaveIdempotencia("k-" + UUID.randomUUID());
    }

    /** Crea una operación a otro banco ya cerrada con el resultado indicado por la cámara. */
    private UUID operacionCerrada(String respuestaDeLaCamara) {
        UUID cuenta = CuentasDePrueba.registrar(Moneda.PEN);
        operar.depositar(new ComandoDeposito(USUARIO, clave(), cuenta, soles("500.00")));
        UUID id = interbancaria.solicitar(new ComandoInterbancario(USUARIO, clave(), cuenta, CCI, soles("50.00")))
                .transferencia().id();
        CamaraDePrueba.responder(id, respuestaDeLaCamara, "RECHAZADA".equals(respuestaDeLaCamara) ? "Cuenta destino inexistente" : null);
        avance.procesarPendientes();
        jdbc.sql("UPDATE interbancarias SET proximo_intento_en = now() WHERE transferencia_id = :id").param("id", id).update();
        avance.procesarPendientes();
        return id;
    }

    @Test
    void cuandoTodoCoincideNoHayDiferencias() {
        UUID completada = operacionCerrada("ACEPTADA");
        UUID reversada = operacionCerrada("RECHAZADA");
        CamaraDePrueba.DEL_DIA.add(new RegistroRemoto(completada, "ACEPTADA", soles("50.00")));
        CamaraDePrueba.DEL_DIA.add(new RegistroRemoto(reversada, "RECHAZADA", soles("50.00")));

        ReporteDeConciliacion reporte = conciliar.conciliar(hoy);

        assertEquals(2, reporte.totalLocales());
        assertEquals(2, reporte.totalRemotos());
        assertEquals(2, reporte.coinciden());
        assertTrue(reporte.diferencias().isEmpty());
    }

    @Test
    void detectaUnaOperacionCompletadaAquiQueLaCamaraRechazo() {
        UUID completada = operacionCerrada("ACEPTADA");
        CamaraDePrueba.DEL_DIA.add(new RegistroRemoto(completada, "RECHAZADA", soles("50.00")));

        ReporteDeConciliacion reporte = conciliar.conciliar(hoy);

        assertEquals(1, reporte.diferencias().size());
        assertEquals("COMPLETADA_LOCAL_RECHAZADA_REMOTA", reporte.diferencias().get(0).tipo());
        assertEquals(completada.toString(), reporte.diferencias().get(0).referencia().toString());
    }

    @Test
    void detectaOperacionesQueSoloExistenEnUnLado() {
        operacionCerrada("ACEPTADA");
        CamaraDePrueba.DEL_DIA.add(new RegistroRemoto(UUID.randomUUID(), "ACEPTADA", soles("10.00")));

        ReporteDeConciliacion reporte = conciliar.conciliar(hoy);

        assertEquals(2, reporte.diferencias().size());
        assertEquals("NO_EXISTE_EN_CAMARA", reporte.diferencias().get(0).tipo());
        assertEquals("NO_EXISTE_LOCALMENTE", reporte.diferencias().get(1).tipo());
    }
}
