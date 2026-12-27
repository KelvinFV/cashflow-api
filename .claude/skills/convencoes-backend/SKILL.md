---
name: convencoes-backend
description: Convenções de código do backend do CashFlow (pacotes, camadas, DTOs, Flyway, dinheiro, erros). Use ao escrever ou revisar código Java em backend/.
user-invocable: false
---

- Pacote base com.kelvinfv.cashflow, um subpacote por módulo: auth, contas, importacao, categorias, transacoes, orcamentos, metas, relatorios, comum.
- Camadas: Controller fino (valida e converte), Service com as regras e @Transactional, Repository Spring Data. Injeção por construtor. Sem Lombok: use records para DTOs.
- Todo método de Repository que busca dados de usuário recebe o id do usuário (ex.: findByIdAndUsuarioId). Nunca findById puro em recurso de usuário.
- Flyway: V1__descricao.sql, V2__..., nunca edite uma migration já aplicada, crie outra.
- Dinheiro: centavos em long/BIGINT (ou BigDecimal escala 2). Nunca double ou float.
- Datas de transação em LocalDate; instantes técnicos (criado_em) em Instant/TIMESTAMPTZ.
- Erros: @RestControllerAdvice devolvendo ProblemDetail, mensagens em português, sem stack trace na resposta.
- Validação com Bean Validation nos DTOs de entrada.
- Configuração sensível (banco, segredo do JWT) só por variável de ambiente; valores padrão só no perfil de desenvolvimento.
- SQL nativo sempre com parâmetros nomeados, nunca concatenando texto.
- Confirmação de importação numa única transação: ou grava o lote inteiro, ou nada.
