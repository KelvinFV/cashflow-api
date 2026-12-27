-- As FKs compostas com usuario_id abaixo impedem, no próprio banco, ligar dados de usuários diferentes.
ALTER TABLE contas ADD CONSTRAINT uk_contas_id_usuario UNIQUE (id, usuario_id);

CREATE TABLE categorias (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    usuario_id BIGINT      NOT NULL,
    nome       VARCHAR(60) NOT NULL,
    criado_em  TIMESTAMPTZ NOT NULL,
    CONSTRAINT fk_categorias_usuario FOREIGN KEY (usuario_id) REFERENCES usuarios (id),
    CONSTRAINT uk_categorias_id_usuario UNIQUE (id, usuario_id)
);

CREATE UNIQUE INDEX uk_categorias_usuario_nome ON categorias (usuario_id, lower(nome));

CREATE TABLE regras (
    id                BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    usuario_id        BIGINT       NOT NULL,
    texto             VARCHAR(200) NOT NULL,
    texto_normalizado TEXT         NOT NULL,
    categoria_id      BIGINT       NOT NULL,
    prioridade        INTEGER      NOT NULL,
    criado_em         TIMESTAMPTZ  NOT NULL,
    CONSTRAINT fk_regras_categoria FOREIGN KEY (categoria_id, usuario_id)
        REFERENCES categorias (id, usuario_id) ON DELETE CASCADE,
    CONSTRAINT ck_regras_texto CHECK (texto_normalizado <> '')
);

CREATE INDEX idx_regras_usuario_ordem ON regras (usuario_id, prioridade, id);
CREATE INDEX idx_regras_categoria ON regras (categoria_id);

-- descricao_original nunca muda: é ela que vai identificar transações repetidas na importação.
-- As colunas normalizadas são TEXT porque passar para maiúsculas pode aumentar o texto (ß vira SS).
CREATE TABLE transacoes (
    id                             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    usuario_id                     BIGINT       NOT NULL,
    conta_id                       BIGINT       NOT NULL,
    data                           DATE         NOT NULL,
    descricao                      VARCHAR(255) NOT NULL,
    descricao_normalizada          TEXT         NOT NULL,
    descricao_original             VARCHAR(255) NOT NULL,
    descricao_original_normalizada TEXT         NOT NULL,
    valor_centavos                 BIGINT       NOT NULL,
    categoria_id                   BIGINT,
    categoria_manual               BOOLEAN      NOT NULL,
    criado_em                      TIMESTAMPTZ  NOT NULL,
    CONSTRAINT fk_transacoes_conta FOREIGN KEY (conta_id, usuario_id) REFERENCES contas (id, usuario_id),
    CONSTRAINT fk_transacoes_categoria FOREIGN KEY (categoria_id, usuario_id)
        REFERENCES categorias (id, usuario_id) ON DELETE SET NULL (categoria_id),
    CONSTRAINT ck_transacoes_valor
        CHECK (valor_centavos <> 0 AND valor_centavos BETWEEN -1000000000000 AND 1000000000000)
);

CREATE INDEX idx_transacoes_usuario_data ON transacoes (usuario_id, data DESC, id DESC);
CREATE INDEX idx_transacoes_conta ON transacoes (conta_id);
CREATE INDEX idx_transacoes_categoria ON transacoes (categoria_id);

-- Categorias padrão para quem se cadastrou antes desta versão (as mesmas de CategoriaService.PADRAO).
INSERT INTO categorias (usuario_id, nome, criado_em)
SELECT u.id, padrao.nome, now()
FROM usuarios u
CROSS JOIN (VALUES ('Alimentação'), ('Mercado'), ('Transporte'), ('Moradia'), ('Saúde'), ('Educação'),
                   ('Lazer'), ('Compras'), ('Assinaturas'), ('Salário'), ('Outros')) AS padrao (nome);
