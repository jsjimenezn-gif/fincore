-- De aquí salen los números de cuenta: una secuencia nunca repite un número, aunque dos operadores abran cuentas a la vez.
CREATE SEQUENCE seq_numero_cuenta START WITH 1 INCREMENT BY 1;

CREATE TABLE cuentas (
    id             UUID PRIMARY KEY,
    customer_id    UUID         NOT NULL,
    tipo           VARCHAR(20)  NOT NULL,
    moneda         VARCHAR(3)   NOT NULL,
    numero_cuenta  VARCHAR(12)  NOT NULL,
    cci            VARCHAR(20)  NOT NULL,
    estado         VARCHAR(20)  NOT NULL,
    motivo_bloqueo VARCHAR(200),
    abierta_en     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    version        BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT uq_cuentas_numero UNIQUE (numero_cuenta),
    CONSTRAINT uq_cuentas_cci UNIQUE (cci),
    CONSTRAINT ck_cuentas_moneda CHECK (moneda IN ('PEN', 'USD'))
);

CREATE INDEX idx_cuentas_cliente ON cuentas (customer_id);
