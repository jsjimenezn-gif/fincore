package pe.fincore.transaction_service.infrastructure.persistence;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import pe.fincore.transaction_service.domain.model.Dinero;
import pe.fincore.transaction_service.domain.model.LimiteOperativo;
import pe.fincore.transaction_service.domain.model.Moneda;
import pe.fincore.transaction_service.domain.model.TipoCuenta;
import pe.fincore.transaction_service.domain.ports.LimiteRepository;

import java.util.Optional;

@Component
public class LimiteJdbcAdapter implements LimiteRepository {

    private final JdbcClient jdbc;

    public LimiteJdbcAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<LimiteOperativo> buscar(Moneda moneda, TipoCuenta tipoCuenta) {
        return jdbc.sql("SELECT max_por_operacion, max_diario FROM limites_operativos "
                        + "WHERE moneda = :moneda AND tipo_cuenta = :tipo")
                .param("moneda", moneda.name())
                .param("tipo", tipoCuenta.name())
                .query((rs, fila) -> new LimiteOperativo(moneda, tipoCuenta,
                        new Dinero(rs.getBigDecimal("max_por_operacion"), moneda),
                        new Dinero(rs.getBigDecimal("max_diario"), moneda)))
                .optional();
    }
}
