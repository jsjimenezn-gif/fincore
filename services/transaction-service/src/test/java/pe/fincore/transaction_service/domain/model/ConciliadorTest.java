package pe.fincore.transaction_service.domain.model;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConciliadorTest {

    private static final LocalDate FECHA = LocalDate.of(2026, 11, 30);

    private static Dinero soles(String monto) {
        return Dinero.de(monto, Moneda.PEN);
    }

    private ReporteDeConciliacion comparar(List<RegistroLocal> locales, List<RegistroRemoto> remotos) {
        return Conciliador.comparar(FECHA, locales, remotos);
    }

    @Test
    void sinOperacionesNoHayDiferencias() {
        ReporteDeConciliacion reporte = comparar(List.of(), List.of());

        assertEquals(0, reporte.coinciden());
        assertTrue(reporte.diferencias().isEmpty());
    }

    @Test
    void lasTresCombinacionesCorrectasCoinciden() {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        UUID c = UUID.randomUUID();

        ReporteDeConciliacion reporte = comparar(
                List.of(new RegistroLocal(a, EstadoTransferencia.COMPLETADA, soles("50")),
                        new RegistroLocal(b, EstadoTransferencia.REVERSADA, soles("60")),
                        new RegistroLocal(c, EstadoTransferencia.EN_PROCESO, soles("70"))),
                List.of(new RegistroRemoto(a, "ACEPTADA", soles("50")),
                        new RegistroRemoto(b, "RECHAZADA", soles("60")),
                        new RegistroRemoto(c, "PENDIENTE", soles("70"))));

        assertEquals(3, reporte.coinciden());
        assertTrue(reporte.diferencias().isEmpty());
        assertEquals(3, reporte.totalLocales());
        assertEquals(3, reporte.totalRemotos());
    }

    @Test
    void detectaUnaOperacionCompletadaAquiYRechazadaPorLaCamara() {
        UUID a = UUID.randomUUID();

        ReporteDeConciliacion reporte = comparar(List.of(new RegistroLocal(a, EstadoTransferencia.COMPLETADA, soles("50"))),
                List.of(new RegistroRemoto(a, "RECHAZADA", soles("50"))));

        assertEquals(0, reporte.coinciden());
        assertEquals("COMPLETADA_LOCAL_RECHAZADA_REMOTA", reporte.diferencias().get(0).tipo());
    }

    @Test
    void detectaUnaOperacionRevertidaAquiYAceptadaPorLaCamara() {
        UUID a = UUID.randomUUID();

        ReporteDeConciliacion reporte = comparar(List.of(new RegistroLocal(a, EstadoTransferencia.REVERSADA, soles("50"))),
                List.of(new RegistroRemoto(a, "ACEPTADA", soles("50"))));

        assertEquals("REVERSADA_LOCAL_ACEPTADA_REMOTA", reporte.diferencias().get(0).tipo());
    }

    @Test
    void detectaUnResultadoQueAunNoSeAplicoAqui() {
        UUID a = UUID.randomUUID();

        ReporteDeConciliacion reporte = comparar(List.of(new RegistroLocal(a, EstadoTransferencia.EN_PROCESO, soles("50"))),
                List.of(new RegistroRemoto(a, "ACEPTADA", soles("50"))));

        assertEquals("RESULTADO_NO_APLICADO", reporte.diferencias().get(0).tipo());
    }

    @Test
    void detectaOperacionesQueSoloExistenEnUnLado() {
        UUID soloAqui = UUID.randomUUID();
        UUID soloAlla = UUID.randomUUID();

        ReporteDeConciliacion reporte = comparar(List.of(new RegistroLocal(soloAqui, EstadoTransferencia.COMPLETADA, soles("50"))),
                List.of(new RegistroRemoto(soloAlla, "ACEPTADA", soles("50"))));

        assertEquals(2, reporte.diferencias().size());
        assertEquals("NO_EXISTE_EN_CAMARA", reporte.diferencias().get(0).tipo());
        assertEquals("NO_EXISTE_LOCALMENTE", reporte.diferencias().get(1).tipo());
    }

    @Test
    void detectaMontosDistintos() {
        UUID a = UUID.randomUUID();

        ReporteDeConciliacion reporte = comparar(List.of(new RegistroLocal(a, EstadoTransferencia.COMPLETADA, soles("50"))),
                List.of(new RegistroRemoto(a, "ACEPTADA", soles("500"))));

        assertEquals("MONTO_DISTINTO", reporte.diferencias().get(0).tipo());
    }

    @Test
    void unEstadoLocalQueNoDeberiaEstarAhiSeReporta() {
        UUID a = UUID.randomUUID();

        ReporteDeConciliacion reporte = comparar(List.of(new RegistroLocal(a, EstadoTransferencia.RECHAZADA, soles("50"))),
                List.of(new RegistroRemoto(a, "ACEPTADA", soles("50"))));

        assertEquals("ESTADO_LOCAL_INESPERADO", reporte.diferencias().get(0).tipo());
    }

    @Test
    void lasCoincidenciasYLasDiferenciasSeCuentanPorSeparado() {
        UUID bien = UUID.randomUUID();
        UUID mal = UUID.randomUUID();

        ReporteDeConciliacion reporte = comparar(
                List.of(new RegistroLocal(bien, EstadoTransferencia.COMPLETADA, soles("10")),
                        new RegistroLocal(mal, EstadoTransferencia.COMPLETADA, soles("20"))),
                List.of(new RegistroRemoto(bien, "ACEPTADA", soles("10")),
                        new RegistroRemoto(mal, "RECHAZADA", soles("20"))));

        assertEquals(1, reporte.coinciden());
        assertEquals(1, reporte.diferencias().size());
        assertEquals(mal, reporte.diferencias().get(0).referencia());
    }
}
