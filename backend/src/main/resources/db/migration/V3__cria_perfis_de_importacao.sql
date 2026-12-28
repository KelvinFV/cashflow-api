-- Cada perfil guarda o layout do CSV de um banco. As colunas do arquivo são numeradas a partir de 0.
CREATE TABLE perfis_de_importacao (
    id                BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    usuario_id        BIGINT      NOT NULL,
    nome              VARCHAR(60) NOT NULL,
    separador         VARCHAR(20) NOT NULL,
    separador_decimal VARCHAR(20) NOT NULL,
    tem_cabecalho     BOOLEAN     NOT NULL,
    coluna_data       INTEGER     NOT NULL,
    coluna_descricao  INTEGER     NOT NULL,
    coluna_valor      INTEGER,
    coluna_debito     INTEGER,
    coluna_credito    INTEGER,
    inverter_sinal    BOOLEAN     NOT NULL,
    -- Os nomes das colunas do arquivo, na ordem: o perfil só é sugerido para um arquivo com este cabeçalho.
    cabecalho         VARCHAR(255)[],
    criado_em         TIMESTAMPTZ NOT NULL,
    CONSTRAINT fk_perfis_usuario FOREIGN KEY (usuario_id) REFERENCES usuarios (id),
    CONSTRAINT ck_perfis_separador CHECK (separador IN ('PONTO_E_VIRGULA', 'VIRGULA')),
    CONSTRAINT ck_perfis_separador_decimal CHECK (separador_decimal IN ('VIRGULA', 'PONTO')),
    -- Um CHECK aceita resultado nulo, então as colunas opcionais podem ficar vazias.
    CONSTRAINT ck_perfis_faixa_das_colunas CHECK (
        coluna_data BETWEEN 0 AND 49 AND coluna_descricao BETWEEN 0 AND 49 AND coluna_valor BETWEEN 0 AND 49
        AND coluna_debito BETWEEN 0 AND 49 AND coluna_credito BETWEEN 0 AND 49),
    CONSTRAINT ck_perfis_cabecalho CHECK (tem_cabecalho = (cabecalho IS NOT NULL)),
    CONSTRAINT ck_perfis_tamanho_do_cabecalho CHECK (
        cardinality(cabecalho) BETWEEN 1 AND 50 AND array_position(cabecalho, NULL) IS NULL),
    -- Com débito e crédito, o sinal vem da coluna.
    CONSTRAINT ck_perfis_inverter_sinal CHECK (NOT inverter_sinal OR coluna_valor IS NOT NULL),
    -- Ou a coluna do valor, ou o par débito e crédito.
    CONSTRAINT ck_perfis_valor_ou_par CHECK (
        (coluna_valor IS NOT NULL AND coluna_debito IS NULL AND coluna_credito IS NULL)
        OR (coluna_valor IS NULL AND coluna_debito IS NOT NULL AND coluna_credito IS NOT NULL)),
    CONSTRAINT ck_perfis_colunas_distintas CHECK (
        coluna_data <> coluna_descricao
        AND coluna_valor NOT IN (coluna_data, coluna_descricao)
        AND coluna_debito NOT IN (coluna_data, coluna_descricao)
        AND coluna_credito NOT IN (coluna_data, coluna_descricao, coluna_debito))
);

CREATE UNIQUE INDEX uk_perfis_usuario_nome ON perfis_de_importacao (usuario_id, lower(nome));

-- Usado para reconhecer transações já importadas. Não é único: duas compras iguais no mesmo dia são legítimas.
CREATE INDEX idx_transacoes_impressao_digital
    ON transacoes (conta_id, data, valor_centavos, descricao_original_normalizada);

-- O índice novo começa por conta_id e atende também a chave estrangeira da conta.
DROP INDEX idx_transacoes_conta;
