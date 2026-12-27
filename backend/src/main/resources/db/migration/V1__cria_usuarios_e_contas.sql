CREATE TABLE usuarios (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    nome       VARCHAR(100) NOT NULL,
    email      VARCHAR(254) NOT NULL,
    senha_hash VARCHAR(100) NOT NULL,
    criado_em  TIMESTAMPTZ  NOT NULL
);

CREATE UNIQUE INDEX uk_usuarios_email ON usuarios (lower(email));

CREATE TABLE contas (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    usuario_id BIGINT      NOT NULL,
    nome       VARCHAR(60) NOT NULL,
    tipo       VARCHAR(20) NOT NULL,
    criado_em  TIMESTAMPTZ NOT NULL,
    CONSTRAINT fk_contas_usuario FOREIGN KEY (usuario_id) REFERENCES usuarios (id),
    CONSTRAINT uk_contas_usuario_nome UNIQUE (usuario_id, nome),
    CONSTRAINT ck_contas_tipo CHECK (tipo IN ('CORRENTE', 'CARTAO', 'CARTEIRA'))
);

CREATE INDEX idx_contas_usuario_id ON contas (usuario_id);
