# CashFlow

App de finanças pessoais, em construção. Já dá para lançar receitas e despesas pelas telas e deixar que regras escolham a categoria pela descrição. A API é em Spring Boot e o frontend, em React.

<!-- TODO: link da demo -->
<!-- TODO: aviso de que o servidor grátis leva até 1 minuto para acordar (quando houver deploy) -->
<!-- TODO: captura do painel em docs/imagens/ -->

## Funcionalidades

- Criar um cadastro e entrar com e-mail e senha. Cada pessoa só vê os próprios dados.
- Organizar o dinheiro em contas: corrente, cartão ou carteira.
- Lançar despesas e receitas em reais, corrigir a descrição e a categoria, e apagar o que foi lançado errado.
- Encontrar transações por texto, período, conta e categoria.
- Começar com uma lista pronta de categorias e adaptá-la.
- Criar regras: se a descrição contém o texto da regra, a transação recebe a categoria dela. Maiúsculas e acentos não fazem diferença.
- Ao trocar a categoria de uma transação, criar na hora uma regra para as próximas parecidas.
- Reaplicar as regras às transações antigas, sem mexer nas categorias escolhidas à mão.

Para desenvolvedores, a API tem documentação interativa com Swagger e devolve os erros em português, no formato `application/problem+json`:

| Método | Rota | Precisa de token |
| --- | --- | --- |
| POST | `/api/auth/cadastro` | Não |
| POST | `/api/auth/login` | Não |
| GET | `/api/auth/eu` | Sim |
| GET, POST | `/api/contas` | Sim |
| GET, PUT, DELETE | `/api/contas/{id}` | Sim |
| GET, POST | `/api/categorias` | Sim |
| GET, PUT, DELETE | `/api/categorias/{id}` | Sim |
| GET, POST | `/api/regras` | Sim |
| GET, PUT, DELETE | `/api/regras/{id}` | Sim |
| POST | `/api/regras/reaplicar` | Sim |
| GET, POST | `/api/transacoes` | Sim |
| GET, PUT, DELETE | `/api/transacoes/{id}` | Sim |

<!-- TODO: capturas das telas em docs/imagens/ -->

## Arquitetura

Linha cheia: já existe. Linha tracejada: planejado.

```mermaid
flowchart LR
    subgraph front["Frontend React"]
        telas["cadastro, login, transações, contas, categorias, regras"]
        telasFuturas["painel com gráficos, importação CSV (planejados)"]
    end

    telas --> api
    telasFuturas -.-> api
    swagger["Swagger UI"] --> api

    subgraph api["API Spring Boot"]
        auth["auth: cadastro, login, JWT"]
        contas["contas"]
        categorias["categorias: categorias e regras"]
        transacoes["transacoes"]
        futuros["importação CSV, orçamentos, metas, relatórios (planejados)"]
    end

    auth --> banco[("PostgreSQL + Flyway")]
    contas --> banco
    categorias --> banco
    transacoes --> banco
    futuros -.-> banco

    classDef planejado stroke-dasharray: 5 5
    class telasFuturas,futuros planejado
```

## Decisões técnicas

- Dados de outro usuário respondem 404, como se não existissem, e o banco impede ligar dados de usuários diferentes.
- Dinheiro em centavos, em número inteiro.
- Regras reaplicadas em um único `UPDATE` no banco.
- JWT com o suporte do próprio Spring Security, sem biblioteca extra.
- Conflitos decididos pelas restrições únicas do banco.
- O jar não sobe se faltar configuração sensível.
- Espera máxima de 2 segundos por um bloqueio no banco.
- Token no `sessionStorage`: a sessão termina ao fechar a aba.
- CSS próprio, sem biblioteca de interface.

Motivos e custos em [docs/decisoes.md](docs/decisoes.md).

## Como rodar

Requisitos: JDK 25 ou mais novo, PostgreSQL 17 local e Node 24 (24.15 ou mais novo). O Maven vem pelo wrapper do projeto.

### 1. Criar os bancos

Abra o `psql` como administrador do PostgreSQL. No Windows, ele não entra no PATH:

```powershell
& "C:\Program Files\PostgreSQL\17\bin\psql.exe" -U postgres
```

No Linux:

```sh
sudo -u postgres psql
```

No macOS, use `psql` com o usuário administrador da sua instalação.

Depois, execute:

```sql
CREATE USER cashflow WITH PASSWORD 'cashflow_local';
CREATE DATABASE cashflow OWNER cashflow;
CREATE DATABASE cashflow_test OWNER cashflow;
```

Essa senha é só para desenvolvimento e é o padrão do perfil `dev`. O Flyway cria as tabelas quando a aplicação sobe.

### 2. Backend

Windows (PowerShell):

```powershell
cd backend
.\mvnw.cmd spring-boot:run
```

Linux/macOS:

```sh
cd backend
sh mvnw spring-boot:run
```

O comando ativa o perfil `dev`, e nenhuma variável de ambiente é necessária. A API fica em `http://localhost:8080`.

### 3. Frontend

Deixe o backend rodando e abra um segundo terminal na pasta do projeto. Os comandos são os mesmos no Windows, no Linux e no macOS:

```sh
cd frontend
npm install
npm run dev
```

O `npm install` só é necessário na primeira vez. Abra http://localhost:5173. Use `localhost`, e não `127.0.0.1`: a API só aceita a primeira origem (CORS).

### 4. Usar pelas telas

1. Clique em **Criar cadastro** e preencha nome, e-mail e senha. Você já entra em seguida.
2. Em **Contas**, crie uma conta.
3. Em **Regras**, crie uma regra: quando a descrição contém `uber`, usar a categoria Transporte.
4. Em **Transações**, clique em **Lançar transação**. Informe o valor `25,90`, a descrição `UBER *TRIP` e a conta, e deixe a categoria em "Automática, pelas regras".
5. A despesa aparece na lista já em Transporte.

Se a regra for criada depois da transação, use **Reaplicar às transações antigas**, em **Regras**.

### 5. Alternativa para desenvolvedores: Swagger

1. Abra http://localhost:8080/swagger-ui.html.
2. Execute `POST /api/auth/cadastro` ou `POST /api/auth/login`.
3. Copie o valor de `token` da resposta.
4. Clique em **Authorize**, cole o token e confirme.

Para ver uma regra funcionando (troque os ids pelos que a API devolver):

1. Em `POST /api/contas`, crie uma conta e anote o `id`:

   ```json
   { "nome": "Conta corrente", "tipo": "CORRENTE" }
   ```

2. Em `GET /api/categorias`, anote o `id` de "Transporte".
3. Em `POST /api/regras`, crie a regra. A menor prioridade é avaliada primeiro:

   ```json
   { "texto": "uber", "categoriaId": 3, "prioridade": 10 }
   ```

4. Em `POST /api/transacoes`, lance uma despesa de R$ 25,90, sem informar a categoria. O valor é em centavos: negativo é despesa, positivo é receita.

   ```json
   { "contaId": 1, "data": "2026-01-15", "descricao": "UBER *TRIP", "valorCentavos": -2590 }
   ```

5. A resposta traz `categoria` com o nome "Transporte" e `categoriaManual` como `false`.

Se a regra for criada depois da transação, use `POST /api/regras/reaplicar`.

### Variáveis de ambiente

Backend:

| Variável | Para que serve | Sem perfil (jar) | Perfil `dev` |
| --- | --- | --- | --- |
| `DB_URL` | URL JDBC do PostgreSQL | Obrigatória | `jdbc:postgresql://localhost:5432/cashflow` |
| `DB_USUARIO` | Usuário do banco | Obrigatória | `cashflow` |
| `DB_SENHA` | Senha do banco | Obrigatória | `cashflow_local` |
| `JWT_SEGREDO` | Segredo que assina o token, com pelo menos 32 bytes | Obrigatória | Valor só para desenvolvimento |
| `JWT_VALIDADE` | Duração do token | `1h` | `1h` |
| `CORS_ORIGENS` | Origens aceitas, separadas por vírgula | `https://kelvinfv.github.io,http://localhost:5173` | O mesmo |
| `PORT` | Porta HTTP | `8080` | `8080` |

Os testes usam `DB_URL_TESTE` no lugar de `DB_URL`, com padrão `jdbc:postgresql://localhost:5432/cashflow_test`. `DB_USUARIO` e `DB_SENHA` também valem para eles.

Frontend:

| Variável | Para que serve | `npm run build` | `npm run dev` |
| --- | --- | --- | --- |
| `VITE_API_URL` | Endereço da API, sem barra no fim | Obrigatória, com `https://` | `http://localhost:8080` |

O valor fica gravado no build. Para mudá-lo na sua máquina, copie `frontend/.env.example` para `frontend/.env.local`.

## Testes

<!-- TODO: selo do CI -->

### Backend

Os testes de integração usam o PostgreSQL local e apagam os dados do banco `cashflow_test`. Eles se recusam a limpar um banco com outro nome.

Windows (PowerShell):

```powershell
cd backend
.\mvnw.cmd clean test
```

Linux/macOS:

```sh
cd backend
sh mvnw clean test
```

### Frontend

Análise do código, testes e build, sem precisar do backend:

```sh
cd frontend
npm run lint
npm test -- --run
npm run build:local
```

O `build:local` usa a API deste computador e precisa de `VITE_API_URL=http://localhost:8080`, por exemplo em `frontend/.env.local` (copie de `.env.example`). Para publicar, use `npm run build` com `VITE_API_URL` em `https://`.

## Limitações

- Sem limite de tentativas de login.
- Sem recuperação de senha.
- Sem refresh token: quando o token expira, é preciso entrar de novo.
- Swagger público, sem login.
- Valor, data e conta de uma transação não podem ser editados: apague e lance de novo.
- Uma conta só pode ser apagada quando não tem transações.
- Até 200 regras por usuário.
- Criar ou alterar uma regra não muda as transações já lançadas: é preciso reaplicar.

## Próximas etapas

Nada desta lista existe ainda:

- Importação de extrato CSV, com tela de prévia e detecção de duplicatas.
- Orçamentos, metas, relatórios e painel com gráficos.
- Modo demo.
- CI e deploy.

## Deploy

Planejado: banco no Neon, API no Render e frontend no GitHub Pages. A API vai precisar das variáveis marcadas como obrigatórias em [Variáveis de ambiente](#variáveis-de-ambiente), com `DB_URL` apontando para a conexão direta do banco ([motivo](docs/decisoes.md#espera-máxima-de-2-segundos-por-bloqueio-no-banco)). O build do frontend vai precisar de `VITE_API_URL`.

<!-- TODO: passo a passo do deploy -->

## Licença

[MIT](LICENSE)
