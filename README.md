# CashFlow

App de finanças pessoais, em construção. Hoje existe a API em Spring Boot, com cadastro, login e contas do usuário.

<!-- TODO: link da demo -->
<!-- TODO: aviso de que o servidor grátis leva até 1 minuto para acordar (quando houver deploy) -->
<!-- TODO: captura do painel em docs/imagens/ -->

## Funcionalidades

- Cadastro e login com e-mail e senha, com token JWT.
- Contas dos tipos `CORRENTE`, `CARTAO` e `CARTEIRA`: criar, listar, consultar, alterar e excluir.
- Cada usuário só acessa as próprias contas.
- Erros em português, no formato `application/problem+json`.
- Documentação interativa com Swagger.

| Método | Rota | Precisa de token |
| --- | --- | --- |
| POST | `/api/auth/cadastro` | Não |
| POST | `/api/auth/login` | Não |
| GET | `/api/auth/eu` | Sim |
| GET, POST | `/api/contas` | Sim |
| GET, PUT, DELETE | `/api/contas/{id}` | Sim |

<!-- TODO: capturas das telas em docs/imagens/ -->

## Arquitetura

Linha cheia: já existe. Linha tracejada: planejado.

```mermaid
flowchart LR
    swagger["Swagger UI"] --> api
    front["Frontend React (planejado)"] -.-> api

    subgraph api["API Spring Boot"]
        auth["auth: cadastro, login, JWT"]
        contas["contas"]
        futuros["importação CSV, regras, orçamentos, metas, relatórios (planejados)"]
    end

    auth --> banco[("PostgreSQL + Flyway")]
    contas --> banco
    futuros -.-> banco

    classDef planejado stroke-dasharray: 5 5
    class front,futuros planejado
```

## Decisões técnicas

- Conta de outro usuário responde 404, como se não existisse.
- JWT com o suporte do próprio Spring Security, sem biblioteca extra.
- Conflitos decididos pelas restrições únicas do banco.
- O jar não sobe se faltar configuração sensível.

Motivos e custos em [docs/decisoes.md](docs/decisoes.md).

## Como rodar

Requisitos: JDK 25 ou mais novo e PostgreSQL 17 local. O Maven vem pelo wrapper do projeto.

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

### 3. Testar pelo Swagger

1. Abra http://localhost:8080/swagger-ui.html.
2. Execute `POST /api/auth/cadastro` ou `POST /api/auth/login`.
3. Copie o valor de `token` da resposta.
4. Clique em **Authorize**, cole o token e confirme.

### 4. Frontend

Ainda não existe.

### Variáveis de ambiente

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

## Testes

<!-- TODO: selo do CI -->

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

## Limitações

- Sem limite de tentativas de login.
- Sem recuperação de senha.
- Sem refresh token: quando o token expira, é preciso entrar de novo.
- Swagger público, sem login.

## Próximas etapas

Nada desta lista existe ainda:

- Frontend em React.
- Importação de extrato CSV, com detecção de duplicatas.
- Regras de categorização.
- Orçamentos, metas e relatórios.
- Modo demo.
- CI e deploy.

## Deploy

Planejado: banco no Neon, API no Render e frontend no GitHub Pages. A API vai precisar das variáveis obrigatórias da tabela acima.

<!-- TODO: passo a passo do deploy -->

## Licença

[MIT](LICENSE)
