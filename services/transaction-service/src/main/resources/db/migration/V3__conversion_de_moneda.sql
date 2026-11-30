-- Cotizaciones: un precio fijado por un tiempo limitado, que se puede usar UNA sola vez.
CREATE TABLE cotizaciones (
    id               UUID PRIMARY KEY,
    usuario_id       UUID          NOT NULL,
    moneda_origen    VARCHAR(3)    NOT NULL,
    monto_origen     NUMERIC(19,2) NOT NULL,
    moneda_destino   VARCHAR(3)    NOT NULL,
    monto_destino    NUMERIC(19,2) NOT NULL,
    tasa             NUMERIC(12,4) NOT NULL,
    creada_en        TIMESTAMPTZ   NOT NULL DEFAULT now(),
    expira_en        TIMESTAMPTZ   NOT NULL,
    -- Si tiene valor, la cotización ya se usó.
    transferencia_id UUID REFERENCES transferencias (id),
    CONSTRAINT ck_cotizacion_monedas CHECK (moneda_origen <> moneda_destino),
    CONSTRAINT ck_cotizacion_montos  CHECK (monto_origen > 0 AND monto_destino > 0)
);

ALTER TABLE transferencias DROP CONSTRAINT ck_transferencias_tipo;
ALTER TABLE transferencias ADD CONSTRAINT ck_transferencias_tipo
    CHECK (tipo IN ('TRANSFERENCIA', 'DEPOSITO', 'RETIRO', 'CONVERSION'));

-- Cuentas PUENTE de la mesa de cambio (posición del banco en cada moneda). Son ACREEDORAS: reciben lo que paga el
-- cliente y pagan lo que recibe. Capital inicial SIMULADO, solo para desarrollo.
INSERT INTO cuentas_ledger (cuenta_id, moneda, naturaleza, saldo_contable) VALUES
    ('00000000-0000-0000-0000-00000000c101', 'PEN', 'ACREEDORA', 1000000.00),
    ('00000000-0000-0000-0000-00000000c102', 'USD', 'ACREEDORA',  300000.00);
