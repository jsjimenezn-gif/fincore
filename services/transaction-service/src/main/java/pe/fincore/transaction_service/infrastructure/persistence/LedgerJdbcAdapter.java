package pe.fincore.transaction_service.infrastructure.persistence;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import pe.fincore.transaction_service.domain.model.CuentaLedger;
import pe.fincore.transaction_service.domain.model.Dinero;
import pe.fincore.transaction_service.domain.model.Moneda;
import pe.fincore.transaction_service.domain.model.Naturaleza;
import pe.fincore.transaction_service.domain.ports.AcumuladoDiarioRepository;
import pe.fincore.transaction_service.domain.ports.CuentaPorBloquear;
import pe.fincore.transaction_service.domain.ports.LedgerRepository;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Component
public class LedgerJdbcAdapter implements LedgerRepository, AcumuladoDiarioRepository {

    private static final String SELECCION =
            "SELECT cuenta_id, moneda, naturaleza, saldo_contable, saldo_reservado, version FROM cuentas_ledger WHERE cuenta_id = :id";

    private final JdbcClient jdbc;

    public LedgerJdbcAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Map<UUID, CuentaLedger> bloquear(List<CuentaPorBloquear> pedidas) {
        // Siempre en el mismo orden (por id) para evitar que dos operaciones cruzadas se bloqueen entre sí.
        List<CuentaPorBloquear> ordenadas = pedidas.stream()
                .sorted(Comparator.comparing(CuentaPorBloquear::cuentaId))
                .toList();
        Map<UUID, CuentaLedger> resultado = new LinkedHashMap<>();
        for (CuentaPorBloquear pedida : ordenadas) {
            jdbc.sql("INSERT INTO cuentas_ledger (cuenta_id, moneda, naturaleza) VALUES (:id, :moneda, 'ACREEDORA') "
                            + "ON CONFLICT (cuenta_id) DO NOTHING")
                    .param("id", pedida.cuentaId())
                    .param("moneda", pedida.moneda().name())
                    .update();
            CuentaLedger cuenta = jdbc.sql(SELECCION + " FOR UPDATE")
                    .param("id", pedida.cuentaId())
                    .query(LedgerJdbcAdapter::mapear)
                    .single();
            if (cuenta.moneda() != pedida.moneda()) {
                throw new IllegalArgumentException("La cuenta está en otra moneda");
            }
            resultado.put(cuenta.cuentaId(), cuenta);
        }
        return resultado;
    }

    @Override
    public void guardar(CuentaLedger cuenta) {
        jdbc.sql("UPDATE cuentas_ledger SET saldo_contable = :contable, saldo_reservado = :reservado, "
                        + "version = version + 1, actualizado_en = now() WHERE cuenta_id = :id")
                .param("contable", cuenta.saldoContable().monto())
                .param("reservado", cuenta.saldoReservado().monto())
                .param("id", cuenta.cuentaId())
                .update();
        cuenta.asignarVersion(cuenta.version() == null ? 0L : cuenta.version() + 1);
    }

    @Override
    public Optional<CuentaLedger> buscar(UUID cuentaId) {
        return jdbc.sql(SELECCION).param("id", cuentaId).query(LedgerJdbcAdapter::mapear).optional();
    }

    private static CuentaLedger mapear(ResultSet rs, int fila) throws SQLException {
        Moneda moneda = Moneda.valueOf(rs.getString("moneda"));
        return CuentaLedger.reconstituir(
                rs.getObject("cuenta_id", UUID.class), moneda, Naturaleza.valueOf(rs.getString("naturaleza")),
                new Dinero(rs.getBigDecimal("saldo_contable"), moneda),
                new Dinero(rs.getBigDecimal("saldo_reservado"), moneda), rs.getLong("version"));
    }

    // ----- acumulado diario -----

    @Override
    public Dinero bloquearYObtener(UUID cuentaId, LocalDate fecha, Moneda moneda) {
        jdbc.sql("INSERT INTO acumulados_diarios (cuenta_id, fecha) VALUES (:id, :fecha) ON CONFLICT DO NOTHING")
                .param("id", cuentaId)
                .param("fecha", fecha)
                .update();
        BigDecimal monto = jdbc.sql("SELECT monto FROM acumulados_diarios WHERE cuenta_id = :id AND fecha = :fecha FOR UPDATE")
                .param("id", cuentaId)
                .param("fecha", fecha)
                .query(BigDecimal.class)
                .single();
        return new Dinero(monto, moneda);
    }

    @Override
    public void sumar(UUID cuentaId, LocalDate fecha, Dinero monto) {
        jdbc.sql("UPDATE acumulados_diarios SET monto = monto + :monto WHERE cuenta_id = :id AND fecha = :fecha")
                .param("monto", monto.monto())
                .param("id", cuentaId)
                .param("fecha", fecha)
                .update();
    }

    @Override
    public void restar(UUID cuentaId, LocalDate fecha, Dinero monto) {
        jdbc.sql("UPDATE acumulados_diarios SET monto = GREATEST(monto - :monto, 0) WHERE cuenta_id = :id AND fecha = :fecha")
                .param("monto", monto.monto())
                .param("id", cuentaId)
                .param("fecha", fecha)
                .update();
    }
}
