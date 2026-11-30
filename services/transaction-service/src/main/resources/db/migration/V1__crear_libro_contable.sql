-- LIBRO CONTABLE de FinCore. El dinero siempre es NUMERIC(19,2): nunca decimales «flotantes».

-- Una fila por cuenta con movimientos. Hay dos naturalezas:
--   ACREEDORA: cuentas de los clientes (el banco LES DEBE ese dinero). Un crédito suma, un débito resta.
--   DEUDORA:   cuentas propias del banco (por ejemplo, la caja). Un débito suma, un crédito resta.
CREATE TABLE cuentas_ledger (
    cuenta_id       UUID PRIMARY KEY,
    moneda          VARCHAR(3)    NOT NULL,
    naturaleza      VARCHAR(10)   NOT NULL,
    saldo_contable  NUMERIC(19,2) NOT NULL DEFAULT 0,
    saldo_reservado NUMERIC(19,2) NOT NULL DEFAULT 0,
    version         BIGINT        NOT NULL DEFAULT 0,
    actualizado_en  TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT ck_ledger_moneda     CHECK (moneda IN ('PEN', 'USD')),
    CONSTRAINT ck_ledger_naturaleza CHECK (naturaleza IN ('ACREEDORA', 'DEUDORA')),
    -- Última defensa: aunque el programa fallara, la base de datos jamás permite un saldo negativo.
    CONSTRAINT ck_ledger_saldo      CHECK (saldo_contable >= 0),
    CONSTRAINT ck_ledger_reserva    CHECK (saldo_reservado >= 0 AND saldo_reservado <= saldo_contable)
);

-- Cuentas propias del banco, con identificadores fijos.
INSERT INTO cuentas_ledger (cuenta_id, moneda, naturaleza) VALUES
    ('00000000-0000-0000-0000-00000000c001', 'PEN', 'DEUDORA'),
    ('00000000-0000-0000-0000-00000000c002', 'USD', 'DEUDORA');

CREATE TABLE transferencias (
    id                UUID PRIMARY KEY,
    usuario_id        UUID          NOT NULL,
    tipo              VARCHAR(20)   NOT NULL,
    cuenta_origen_id  UUID          NOT NULL,
    cuenta_destino_id UUID,
    cci_destino       VARCHAR(20),
    monto_origen      NUMERIC(19,2) NOT NULL,
    moneda_origen     VARCHAR(3)    NOT NULL,
    monto_destino     NUMERIC(19,2),
    moneda_destino    VARCHAR(3),
    estado            VARCHAR(20)   NOT NULL,
    motivo            VARCHAR(200),
    creada_en         TIMESTAMPTZ   NOT NULL DEFAULT now(),
    actualizada_en    TIMESTAMPTZ   NOT NULL DEFAULT now(),
    version           BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT ck_transferencias_monto CHECK (monto_origen > 0),
    CONSTRAINT ck_transferencias_tipo  CHECK (tipo IN ('TRANSFERENCIA', 'DEPOSITO', 'RETIRO'))
);
CREATE INDEX idx_transferencias_origen ON transferencias (cuenta_origen_id, creada_en DESC);

-- Los asientos SOLO se agregan: nunca se modifican ni se borran (una corrección es un asiento nuevo).
CREATE TABLE asientos (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    transferencia_id UUID          NOT NULL REFERENCES transferencias (id),
    cuenta_id        UUID          NOT NULL REFERENCES cuentas_ledger (cuenta_id),
    tipo             VARCHAR(10)   NOT NULL,
    monto            NUMERIC(19,2) NOT NULL,
    moneda           VARCHAR(3)    NOT NULL,
    creado_en        TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT ck_asientos_tipo  CHECK (tipo IN ('DEBITO', 'CREDITO')),
    CONSTRAINT ck_asientos_monto CHECK (monto > 0)
);
CREATE INDEX idx_asientos_cuenta        ON asientos (cuenta_id, id DESC);
CREATE INDEX idx_asientos_transferencia ON asientos (transferencia_id);

-- Evita que un reintento (por ejemplo, un doble clic) mueva el dinero dos veces.
CREATE TABLE claves_idempotencia (
    usuario_id       UUID         NOT NULL,
    clave            VARCHAR(64)  NOT NULL,
    huella           VARCHAR(64)  NOT NULL,
    transferencia_id UUID REFERENCES transferencias (id),
    creada_en        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    expira_en        TIMESTAMPTZ  NOT NULL,
    PRIMARY KEY (usuario_id, clave)
);

-- Cuánto ha movido cada cuenta en el día (hora de Lima), para el límite diario.
CREATE TABLE acumulados_diarios (
    cuenta_id UUID          NOT NULL,
    fecha     DATE          NOT NULL,
    monto     NUMERIC(19,2) NOT NULL DEFAULT 0,
    PRIMARY KEY (cuenta_id, fecha),
    CONSTRAINT ck_acumulado_monto CHECK (monto >= 0)
);

CREATE TABLE limites_operativos (
    moneda             VARCHAR(3)    NOT NULL,
    tipo_cuenta        VARCHAR(20)   NOT NULL,
    max_por_operacion  NUMERIC(19,2) NOT NULL,
    max_diario         NUMERIC(19,2) NOT NULL,
    PRIMARY KEY (moneda, tipo_cuenta),
    CONSTRAINT ck_limites_coherentes CHECK (max_diario >= max_por_operacion AND max_por_operacion > 0)
);

-- Valores de ejemplo para desarrollo (ficticios).
INSERT INTO limites_operativos (moneda, tipo_cuenta, max_por_operacion, max_diario) VALUES
    ('PEN', 'AHORRO',     5000.00,  20000.00),
    ('PEN', 'CORRIENTE', 20000.00, 100000.00),
    ('USD', 'AHORRO',     1500.00,   6000.00),
    ('USD', 'CORRIENTE',  6000.00,  30000.00);

-- Eventos pendientes de publicar (patrón Outbox).
CREATE TABLE outbox (
    id          UUID PRIMARY KEY,
    tipo_evento VARCHAR(80) NOT NULL,
    payload     JSONB       NOT NULL,
    creado_en   TIMESTAMPTZ NOT NULL DEFAULT now(),
    publicado_en TIMESTAMPTZ
);
CREATE INDEX idx_outbox_pendientes ON outbox (creado_en) WHERE publicado_en IS NULL;
