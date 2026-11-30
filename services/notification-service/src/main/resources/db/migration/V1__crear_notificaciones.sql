-- Avisos para los clientes. El envío del correo es SIMULADO en esta versión: queda registrado y en el log.
CREATE TABLE notificaciones (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    evento_id  UUID          NOT NULL,
    cliente_id UUID          NOT NULL,
    plantilla  VARCHAR(40)   NOT NULL,
    canal      VARCHAR(20)   NOT NULL,
    asunto     VARCHAR(120)  NOT NULL,
    mensaje    VARCHAR(500)  NOT NULL,
    estado     VARCHAR(20)   NOT NULL,
    intentos   INT           NOT NULL DEFAULT 1,
    creada_en  TIMESTAMPTZ   NOT NULL DEFAULT now(),
    -- Un mismo aviso repetido no genera una segunda notificación al cliente.
    CONSTRAINT uq_notificacion UNIQUE (evento_id, cliente_id, plantilla),
    CONSTRAINT ck_notificacion_estado CHECK (estado IN ('PENDIENTE', 'ENVIADA'))
);
CREATE INDEX idx_notificaciones_cliente ON notificaciones (cliente_id, id DESC);
