CREATE TABLE roles (
    id     SMALLINT PRIMARY KEY,
    nombre VARCHAR(30) NOT NULL UNIQUE
);

INSERT INTO roles (id, nombre) VALUES
    (1, 'CLIENTE'),
    (2, 'OPERADOR'),
    (3, 'AUDITOR');

CREATE TABLE usuarios (
    id                UUID PRIMARY KEY,
    username          VARCHAR(60)  NOT NULL UNIQUE,
    password_hash     VARCHAR(100) NOT NULL,
    estado            VARCHAR(20)  NOT NULL,
    intentos_fallidos INT          NOT NULL DEFAULT 0,
    bloqueado_hasta   TIMESTAMPTZ,
    customer_id       UUID,
    creado_en         TIMESTAMPTZ  NOT NULL DEFAULT now(),
    version           BIGINT       NOT NULL DEFAULT 0
);

CREATE TABLE usuario_roles (
    usuario_id UUID     NOT NULL REFERENCES usuarios (id),
    rol_id     SMALLINT NOT NULL REFERENCES roles (id),
    PRIMARY KEY (usuario_id, rol_id)
);

CREATE TABLE tokens_refresco (
    id         UUID PRIMARY KEY,
    usuario_id UUID         NOT NULL REFERENCES usuarios (id),
    token_hash VARCHAR(100) NOT NULL UNIQUE,
    expira_en  TIMESTAMPTZ  NOT NULL,
    revocado   BOOLEAN      NOT NULL DEFAULT FALSE
);

CREATE INDEX idx_tokens_refresco_usuario ON tokens_refresco (usuario_id);