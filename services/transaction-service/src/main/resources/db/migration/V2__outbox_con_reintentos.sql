-- El Outbox necesita saber en qué estado está cada aviso y cuándo reintentar.
ALTER TABLE outbox
    ADD COLUMN estado               VARCHAR(10) NOT NULL DEFAULT 'PENDIENTE',
    ADD COLUMN intentos             INT         NOT NULL DEFAULT 0,
    ADD COLUMN ultimo_error         VARCHAR(300),
    ADD COLUMN siguiente_intento_en TIMESTAMPTZ NOT NULL DEFAULT now(),
    ADD CONSTRAINT ck_outbox_estado CHECK (estado IN ('PENDIENTE', 'PUBLICADO', 'MUERTO'));

DROP INDEX idx_outbox_pendientes;
CREATE INDEX idx_outbox_pendientes ON outbox (siguiente_intento_en) WHERE estado = 'PENDIENTE';
