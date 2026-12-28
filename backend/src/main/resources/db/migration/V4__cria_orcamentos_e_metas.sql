-- O mês é guardado como o primeiro dia dele. O gasto não é guardado: é somado das transações a cada consulta.
CREATE TABLE orcamentos (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    usuario_id      BIGINT      NOT NULL,
    categoria_id    BIGINT      NOT NULL,
    mes             DATE        NOT NULL,
    limite_centavos BIGINT      NOT NULL,
    criado_em       TIMESTAMPTZ NOT NULL,
    CONSTRAINT fk_orcamentos_categoria FOREIGN KEY (categoria_id, usuario_id)
        REFERENCES categorias (id, usuario_id) ON DELETE CASCADE,
    -- O índice da restrição atende também a listagem do mês e, por usuario_id, a exclusão junto com a categoria.
    CONSTRAINT uk_orcamentos_usuario_mes_categoria UNIQUE (usuario_id, mes, categoria_id),
    CONSTRAINT ck_orcamentos_mes
        CHECK (extract(day FROM mes) = 1 AND mes BETWEEN DATE '1900-01-01' AND DATE '2999-12-01'),
    CONSTRAINT ck_orcamentos_limite CHECK (limite_centavos BETWEEN 1 AND 1000000000000)
);

CREATE TABLE metas (
    id                      BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    usuario_id              BIGINT      NOT NULL,
    nome                    VARCHAR(60) NOT NULL,
    valor_alvo_centavos     BIGINT      NOT NULL,
    valor_guardado_centavos BIGINT      NOT NULL,
    prazo                   DATE        NOT NULL,
    criado_em               TIMESTAMPTZ NOT NULL,
    CONSTRAINT fk_metas_usuario FOREIGN KEY (usuario_id) REFERENCES usuarios (id),
    CONSTRAINT ck_metas_valor_alvo CHECK (valor_alvo_centavos BETWEEN 1 AND 1000000000000),
    CONSTRAINT ck_metas_valor_guardado CHECK (valor_guardado_centavos BETWEEN 0 AND 1000000000000),
    CONSTRAINT ck_metas_prazo CHECK (prazo BETWEEN DATE '1900-01-01' AND DATE '2999-12-31')
);

CREATE INDEX idx_metas_usuario ON metas (usuario_id);

-- Os relatórios por mês usam idx_transacoes_usuario_data, da V2. Um índice de cobertura foi medido e não compensou.
