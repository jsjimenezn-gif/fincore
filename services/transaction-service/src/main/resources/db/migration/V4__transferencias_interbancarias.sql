-- Estado de la SAGA de cada transferencia a otro banco.
CREATE TABLE interbancarias (
    transferencia_id   UUID PRIMARY KEY REFERENCES transferencias (id),
    cliente_origen_id  UUID         NOT NULL,
    cci_destino        VARCHAR(20)  NOT NULL,
    fecha_solicitud    DATE         NOT NULL,
    vence_en           TIMESTAMPTZ  NOT NULL,
    enviada_en         TIMESTAMPTZ,
    proximo_intento_en TIMESTAMPTZ  NOT NULL DEFAULT now(),
    intentos           INT          NOT NULL DEFAULT 0,
    ultimo_error       VARCHAR(300),
    resuelta           BOOLEAN      NOT NULL DEFAULT FALSE,
    resuelta_en        TIMESTAMPTZ,
    -- Una persona debe mirarla: se agotaron los reintentos o la cámara no respondió a tiempo.
    en_revision        BOOLEAN      NOT NULL DEFAULT FALSE
);
CREATE INDEX idx_interbancarias_pendientes ON interbancarias (proximo_intento_en) WHERE NOT resuelta AND NOT en_revision;
CREATE INDEX idx_interbancarias_fecha      ON interbancarias (fecha_solicitud);

ALTER TABLE transferencias DROP CONSTRAINT ck_transferencias_tipo;
ALTER TABLE transferencias ADD CONSTRAINT ck_transferencias_tipo
    CHECK (tipo IN ('TRANSFERENCIA', 'DEPOSITO', 'RETIRO', 'CONVERSION', 'INTERBANCARIA'));
