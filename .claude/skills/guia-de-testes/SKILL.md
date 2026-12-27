---
name: guia-de-testes
description: Como escrever e rodar os testes do CashFlow e quais casos são obrigatórios. Use ao criar, rodar ou corrigir testes.
user-invocable: false
---

Comandos
- Backend: `cd backend; .\mvnw.cmd test` (Windows) ou `./mvnw test`. Banco cashflow_test no PostgreSQL local; no CI, serviço PostgreSQL do Actions.
- Frontend: `cd frontend; npm test -- --run`.

Estilo
- Nomes que dizem o comportamento: deveMarcarComoDuplicadaQuandoTransacaoJaExiste.
- Unitários com JUnit 5 e Mockito, sem Spring. Integração com @SpringBootTest e MockMvc, banco limpo entre testes.
- Frontend com Vitest e Testing Library; mocke o módulo de src/api com vi.mock, sem chamar a rede.
- Testes não dependem de ordem nem de data atual (injete um Clock).

Casos obrigatórios
- Parser: separador ";" e ",", vírgula e ponto decimal, dd/MM/yyyy e yyyy-MM-dd, Latin-1 com acentos, linha inválida vira ERRO sem derrubar o arquivo, limite de linhas e de tamanho.
- Deduplicação: duas compras iguais no mesmo dia gravam as duas; reimportar o mesmo arquivo não grava nada; período sobreposto grava só o que é novo.
- Regras: prioridade, sem regra fica "Sem categoria", reaplicação nas antigas.
- Orçamento: 79% OK, 80% ATENCAO, 100% ESTOURADO.
- Isolamento: usuário A recebe 404 ao ler, editar ou apagar recurso do usuário B, em cada módulo.
- Relatórios: valores conferidos à mão num conjunto pequeno de dados.
