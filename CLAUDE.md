# CashFlow — regras do projeto

App de finanças pessoais para portfólio. Monorepo: backend/ (Java 25, Spring Boot, PostgreSQL, Flyway) e frontend/ (React, Vite, TypeScript). O dono é o Kelvin, no Windows, com pouco espaço em disco.

## Regras gerais
- Commits são do Kelvin. Nunca rode git commit, git push, git tag, nem crie repositório ou branch remota. Ao fim de cada etapa, use a skill mensagem-commit e entregue o bloco para ele copiar.
- Antes de codar uma etapa, mostre um plano curto e espere aprovação.
- Não instale nada global. Sem Docker local e sem Testcontainers. Pergunte antes de adicionar uma dependência que não esteja no plano aprovado.
- Só dados fictícios. Nunca leia, copie ou cite arquivos de extratos/ nem .env.
- Dinheiro em centavos (long) ou BigDecimal com escala 2, nunca double. Datas de transação em LocalDate.
- Toda consulta e todo endpoint filtram pelo usuário logado. Recurso de outro usuário devolve 404.
- Nomes de domínio em português (Conta, Transacao, Orcamento); sufixos técnicos em inglês (Controller, Service, Repository). Comentários, mensagens de erro e README em português.

## Fluxo de cada etapa
1. Sessão principal: plano curto, aprovação do Kelvin.
2. backend-dev e frontend-dev implementam. Rode os dois em paralelo só quando o contrato da API (rotas e DTOs) já estiver definido no plano.
3. test-engineer escreve ou ajusta os testes e roda a suíte. Se um teste falhar por bug no código, ele devolve o diagnóstico e a sessão principal manda o dev certo corrigir.
4. code-reviewer revisa os arquivos alterados. security-reviewer também revisa quando a etapa mexe em login, JWT, importação/upload, consultas por usuário, CORS ou configuração. Passe a cada revisor a lista de arquivos alterados (git status --short).
5. Corrija tudo que vier como Crítico e rode os testes de novo. Os itens "Deveria corrigir" entram no resumo para o Kelvin decidir.
6. docs-writer atualiza README.md e docs/decisoes.md quando a etapa muda algo visível ou uma decisão técnica.
7. Resumo da etapa (o que foi feito, testes com contagem, pendências) e o bloco da skill mensagem-commit. Pare e espere o Kelvin.

## Comandos
- Backend, testes: `cd backend; .\mvnw.cmd test` (Windows) ou `./mvnw test`
- Frontend: `cd frontend; npm run lint; npm test -- --run; npm run build`
