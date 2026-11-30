-- Las órdenes que recibe la cámara interbancaria SIMULADA. La respuesta se decide con unas reglas de ejemplo.
CREATE TABLE envios (
    referencia  UUID PRIMARY KEY,
    cci_destino VARCHAR(20)   NOT NULL,
    monto       NUMERIC(19,2) NOT NULL,
    moneda      VARCHAR(3)    NOT NULL,
    estado      VARCHAR(10)   NOT NULL,
    motivo      VARCHAR(200),
    recibido_en TIMESTAMPTZ   NOT NULL,
    resuelto_en TIMESTAMPTZ,
    CONSTRAINT ck_envios_estado CHECK (estado IN ('PENDIENTE', 'ACEPTADA', 'RECHAZADA')),
    CONSTRAINT ck_envios_monto  CHECK (monto > 0)
);
CREATE INDEX idx_envios_recibido ON envios (recibido_en);
