-- Registro de AUDITORÍA: quién hizo qué, cuándo y con qué resultado. Solo se agrega; nunca se modifica ni se borra.
CREATE TABLE registros_auditoria (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    evento_id        UUID          NOT NULL,
    tipo_evento      VARCHAR(40)   NOT NULL,
    actor_id         UUID          NOT NULL,
    transferencia_id UUID,
    tipo_operacion   VARCHAR(20),
    cuenta_origen_id UUID,
    cuenta_destino_id UUID,
    monto            NUMERIC(19,2),
    moneda           VARCHAR(3),
    resultado        VARCHAR(20)   NOT NULL,
    motivo           VARCHAR(200),
    ocurrido_en      TIMESTAMPTZ   NOT NULL,
    recibido_en      TIMESTAMPTZ   NOT NULL DEFAULT now(),
    -- El mismo aviso puede llegar dos veces (el reparto es «al menos una vez»): este índice lo reconoce.
    CONSTRAINT uq_auditoria_evento UNIQUE (evento_id)
);
CREATE INDEX idx_auditoria_actor         ON registros_auditoria (actor_id, ocurrido_en DESC);
CREATE INDEX idx_auditoria_transferencia ON registros_auditoria (transferencia_id);
CREATE INDEX idx_auditoria_origen        ON registros_auditoria (cuenta_origen_id);
CREATE INDEX idx_auditoria_destino       ON registros_auditoria (cuenta_destino_id);

-- INMUTABILIDAD: la propia base de datos rechaza cualquier intento de modificar, borrar o vaciar la tabla.
CREATE FUNCTION impedir_cambios_de_auditoria() RETURNS trigger AS $$
BEGIN
    RAISE EXCEPTION 'Los registros de auditoría no se pueden modificar ni borrar';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_auditoria_inmutable_filas
    BEFORE UPDATE OR DELETE ON registros_auditoria
    FOR EACH ROW EXECUTE FUNCTION impedir_cambios_de_auditoria();

CREATE TRIGGER trg_auditoria_inmutable_tabla
    BEFORE TRUNCATE ON registros_auditoria
    FOR EACH STATEMENT EXECUTE FUNCTION impedir_cambios_de_auditoria();
