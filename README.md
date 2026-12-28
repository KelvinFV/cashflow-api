# CashFlow

App de finanças pessoais, em construção. Já dá para lançar receitas e despesas, importar o extrato do banco em CSV e deixar que regras escolham a categoria pela descrição. A API é em Spring Boot e o frontend, em React.

<!-- TODO: link da demo -->
<!-- TODO: aviso de que o servidor grátis leva até 1 minuto para acordar (quando houver deploy) -->
<!-- TODO: captura do painel em docs/imagens/ -->

## Funcionalidades

- Criar um cadastro e entrar com e-mail e senha. Cada pessoa só vê os próprios dados.
- Organizar o dinheiro em contas: corrente, cartão ou carteira.
- Lançar despesas e receitas em reais, corrigir a descrição e a categoria, e apagar o que foi lançado errado.
- Importar extratos e faturas em CSV. O app sugere o que é cada coluna e mostra uma prévia com as linhas novas, duplicadas e com erro. Nada é gravado antes da confirmação.
- Importar de novo o mesmo período sem repetir o que já entrou, mesmo que a transação tenha sido renomeada.
- Salvar as colunas de cada banco como perfil. Um arquivo com o mesmo cabeçalho já vem configurado.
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
| POST | `/api/importacoes/analise` | Sim |
| POST | `/api/importacoes/previa` | Sim |
| POST | `/api/importacoes` | Sim |
| GET, POST | `/api/importacoes/perfis` | Sim |
| GET, PUT, DELETE | `/api/importacoes/perfis/{id}` | Sim |

As três rotas que recebem arquivo usam `multipart/form-data`, com a parte `arquivo` e a parte `dados`, em JSON (opcional na análise). A análise sugere as colunas, a prévia confere sem gravar e a última grava.

<!-- TODO: capturas das telas em docs/imagens/ -->

## Arquitetura

Linha cheia: já existe. Linha tracejada: planejado.

```mermaid
flowchart LR
    subgraph front["Frontend React"]
        telas["cadastro, login, transações, importação CSV, contas, categorias, regras"]
        telasFuturas["painel com gráficos (planejado)"]
    end

    telas --> api
    telasFuturas -.-> api
    swagger["Swagger UI"] --> api

    subgraph api["API Spring Boot"]
        auth["auth: cadastro, login, JWT"]
        contas["contas"]
        categorias["categorias: categorias e regras"]
        transacoes["transacoes"]
        importacao["importacao: análise, prévia, gravação e perfis"]
        futuros["orçamentos, metas, relatórios (planejados)"]
    end

    auth --> banco[("PostgreSQL + Flyway")]
    contas --> banco
    categorias --> banco
    transacoes --> banco
    importacao --> banco
    futuros -.-> banco

    classDef planejado stroke-dasharray: 5 5
    class telasFuturas,futuros planejado
```

## Decisões técnicas

- Dados de outro usuário respondem 404, como se não existissem, e o banco impede ligar dados de usuários diferentes.
- Dinheiro em centavos, em número inteiro.
- Regras reaplicadas em um único `UPDATE` no banco.
- Prévia da importação sem guardar o arquivo: a confirmação confere tudo de novo.
- Duplicatas reconhecidas por contagem, porque duas compras iguais no mesmo dia são possíveis.
- Linha duvidosa do CSV vira erro, em vez de palpite.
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

### 5. Testar a importação com os arquivos de exemplo

A pasta [samples/](samples) tem três arquivos com dados fictícios. Os números abaixo valem para contas novas, sem transações.

1. Em **Contas**, crie uma conta corrente e um cartão de crédito.
2. Em **Importar**, escolha a conta corrente e o arquivo `banco-aurora.csv`. Confira as colunas e clique em **Ver a prévia**.
3. A prévia mostra 31 linhas novas e 1 com erro. O erro é proposital: a linha 19 tem a data 31/11, que não existe. Clique em **Importar 31 transações**.
4. Faça a prévia do mesmo arquivo na mesma conta. Agora são 0 novas, 31 duplicadas e o mesmo erro.
5. Ainda na conta corrente, importe `banco-aurora-sobreposto.csv`, que repete parte de novembro. São 13 novas e 12 duplicadas.
6. Escolha o cartão e o arquivo `cartao-horizonte.csv`. É uma fatura, em que as compras aparecem positivas: marque **Inverter o sinal** antes da prévia. São 29 novas, com as compras como despesa.

Para usar o seu próprio extrato, guarde o arquivo fora do repositório ou na pasta `extratos/`. O `.gitignore` ignora essa pasta e qualquer CSV fora de `samples/`.

Limites da importação:

| Limite | Valor | Resposta da API |
| --- | --- | --- |
| Tamanho do arquivo | 1 MB | 413 |
| Linhas de dados por arquivo | 5.000 | 400 |
| Importações ao mesmo tempo, por usuário | 1 | 409 |
| Arquivos em processamento ao mesmo tempo, no servidor | 4 | 503 |
| Perfis por usuário | 50 | 409 |
| Transações por usuário, somando as lançadas à mão | 50.000 | 409 |

### 6. Alternativa para desenvolvedores: Swagger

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

São 882 testes no backend e 334 no frontend.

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

Na importação de CSV:

- Um valor sem sinal, com uma coluna separada dizendo se é débito ou crédito (D/C), ainda não é aceito. A tela avisa quando encontra uma coluna assim.
- Datas só em `dd/mm/aaaa` ou `aaaa-mm-dd`. Ano com dois dígitos vira erro na linha.
- Em arquivo separado por vírgula, uma descrição com vírgula sem aspas seguida de um número com centavos (`LOJA, 45.00`) pode ser lida como valor em alguns formatos. Confira os totais da prévia.
- Uma transação apagada volta como nova se o arquivo for importado de novo.
- Sair da tela no meio perde o andamento: é preciso escolher o arquivo de novo.
- O controle de importações simultâneas fica na memória, então vale para cada instância da API.

## Próximas etapas

Nada desta lista existe ainda:

- Orçamentos, metas, relatórios e painel com gráficos.
- Modo demo.
- CI e deploy.

## Deploy

Planejado: banco no Neon, API no Render e frontend no GitHub Pages. A API vai precisar das variáveis marcadas como obrigatórias em [Variáveis de ambiente](#variáveis-de-ambiente), com `DB_URL` apontando para a conexão direta do banco ([motivo](docs/decisoes.md#espera-máxima-de-2-segundos-por-bloqueio-no-banco)). O build do frontend vai precisar de `VITE_API_URL`.

<!-- TODO: passo a passo do deploy -->

## Licença

[MIT](LICENSE)
