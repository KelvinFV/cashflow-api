# CashFlow

[![CI](https://github.com/KelvinFV/cashflow-api/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/KelvinFV/cashflow-api/actions/workflows/ci.yml)

App de finanças pessoais que importa o extrato do banco em CSV, separa os gastos por categoria e mostra em um painel para onde foi o dinheiro. Também tem orçamentos por mês e metas. A API é em Spring Boot e o frontend, em React.

<!-- TODO: quando a demo estiver no ar, apague " (publicação em andamento: o link ainda não funciona)" da linha abaixo, e este comentário. -->
**Demo:** https://kelvinfv.github.io/cashflow-api/ (publicação em andamento: o link ainda não funciona)

Clique em **Entrar como visitante**: não precisa de cadastro. O servidor é gratuito e dorme sem uso, então a primeira entrada pode levar cerca de 1 minuto.

![Painel de dezembro de 2026 com receitas, despesas e saldo do mês, gráfico de gastos por categoria e lista dos lugares com maior gasto](docs/imagens/painel.jpg)

## Funcionalidades

- Entrar como visitante, com um ano de dados fictícios, ou criar um cadastro e entrar com e-mail e senha. Cada pessoa só vê os próprios dados.
- Ver no painel as receitas, as despesas e o saldo de um mês, os gastos por categoria, os cinco lugares com maior gasto e a evolução em 12 meses.
- Comparar as despesas do mês com a média de até três meses anteriores.
- Definir um orçamento por categoria e mês, com aviso a partir de 80% do limite, e copiar os do mês anterior.
- Criar metas com valor e prazo, e acompanhar quanto falta.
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

### Telas

Todas com dados fictícios.

**Evolução em 12 meses e orçamentos do mês**

![Gráfico de barras com receitas e despesas de janeiro a dezembro de 2026, ao lado dos orçamentos do mês nas situações OK, Atenção e Estourado](docs/imagens/evolucao-e-orcamentos.jpg)

**Transações**

![Lista de transações com filtros por descrição, período, conta e categoria](docs/imagens/transacoes.jpg)

**Prévia da importação de um CSV**

![Prévia da importação com 32 linhas: 31 novas, nenhuma duplicada e 1 com erro](docs/imagens/importacao.jpg)

**No celular, com o tema escuro**

<img src="docs/imagens/celular.jpg" alt="Painel em uma tela de celular, no tema escuro, com o menu na parte de baixo" width="300">

## Modo demo

- Cada visitante recebe uma cópia própria dos dados: 12 meses de transações, duas contas, regras, orçamentos e metas. Ninguém vê nem altera a cópia de outra pessoa.
- Ao clicar em **Sair**, a cópia é apagada.
- A visita vence em 1 hora. Depois disso, ninguém acessa mais os dados, e a próxima limpeza os apaga. Ela roda às 3h (horário de Brasília), quando o servidor sobe e quando entra outro visitante.
- Cabem 50 visitantes ao mesmo tempo. Com a demo cheia, quem chega toma o lugar da visita mais antiga que já tenha pelo menos 20 minutos.
- **Não importe um extrato real na demo.** A tela de importação oferece arquivos de exemplo.

Quem cria um cadastro, em vez de visitar, tem os dados guardados sem prazo.

Para testar na sua máquina, veja [Testar o modo demo](#7-testar-o-modo-demo).

## Arquitetura

```mermaid
flowchart LR
    subgraph front["Frontend React"]
        telas["visita, cadastro, login, transações, importação CSV, contas, categorias, regras"]
        planejamento["orçamentos, metas"]
        painel["painel com gráficos"]
    end

    telas --> api
    planejamento --> api
    painel --> api
    swagger["Swagger UI"] --> api

    subgraph api["API Spring Boot"]
        auth["auth: cadastro, login, JWT"]
        demo["demo: visitantes e limpeza"]
        limites["limites: tentativas e espaço do banco"]
        contas["contas"]
        categorias["categorias: categorias e regras"]
        transacoes["transacoes"]
        importacao["importacao: análise, prévia, gravação e perfis"]
        orcamentos["orcamentos"]
        metas["metas"]
        relatorios["relatorios: totais do painel, somados em SQL"]
    end

    auth --> banco[("PostgreSQL + Flyway")]
    demo --> banco
    limites --> banco
    contas --> banco
    categorias --> banco
    transacoes --> banco
    importacao --> banco
    orcamentos --> banco
    metas --> banco
    relatorios --> banco
```

## Decisões técnicas

- Dados de outro usuário respondem 404, como se não existissem, e o banco impede ligar dados de usuários diferentes.
- Demo com uma cópia dos dados por visitante, em vez de uma conta compartilhada.
- Limite de tentativas em login, cadastro e visita, contado na memória.
- Gravações recusadas antes de o banco encher. Consultar e excluir continuam funcionando.
- Dinheiro em centavos, em número inteiro.
- Relatórios somados em SQL, no banco, com tempo máximo de 5 segundos por consulta.
- Gráficos baixados só no painel, com os mesmos números em texto ou tabela.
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
6. Escolha o cartão e o arquivo `cartao-horizonte.csv`. É uma fatura, em que as compras aparecem positivas: marque **Inverter o sinal** antes da prévia. São 29 novas, com as compras como despesa. Desmarque a linha "Pagamento da fatura", que entraria como receita, e importe as outras 28.

Para usar o seu próprio extrato, guarde o arquivo fora do repositório ou na pasta `extratos/`. O `.gitignore` ignora essa pasta e qualquer CSV fora de `samples/`.

Limites da importação:

| Limite | Valor | Resposta da API |
| --- | --- | --- |
| Tamanho do arquivo | 1 MB | 413 |
| Linhas de dados por arquivo | 5.000 | 400 |
| Arquivos em processamento ao mesmo tempo, por usuário | 1 | 409 |
| Arquivos em processamento ao mesmo tempo, por IP | 2 | 503 |
| Arquivos em processamento ao mesmo tempo, no servidor | 4 | 503 |
| Perfis por usuário | 50 (visitante: 5) | 409 |
| Transações por usuário, somando as lançadas à mão | 10.000 (visitante: 650) | 409 |

Análise, prévia e importação contam como processamento. Se já houver uma análise ou prévia sua em andamento, o pedido novo espera até 5 segundos antes do 409.

### 6. Testar o painel, um orçamento e uma meta

Este roteiro continua o anterior, com os três arquivos importados.

1. Em **Regras**, crie uma regra: quando a descrição contém `mercado`, usar a categoria Mercado. Depois, clique em **Reaplicar às transações antigas**.
2. Abra o **Painel** e escolha novembro de 2026. Ele mostra o resumo do mês, os gastos por categoria e os lugares com maior gasto. O que nenhuma regra pegou aparece em "Sem categoria".
3. Em **Orçamentos**, escolha novembro de 2026 e clique em **Novo orçamento**. Use a categoria Mercado e o limite `1500,00`. O gasto é de R$ 1.200,00, ou 80% do limite, e a situação é "Atenção".
4. Passe para dezembro de 2026 e clique em **Copiar de novembro de 2026**. O mesmo limite passa a valer em dezembro.
5. Em **Metas**, clique em **Nova meta**. Informe um nome, `3000,00` para juntar, `750,00` já guardados e um prazo futuro. A meta aparece com 25%. Para registrar o que guardar depois, use **Atualizar valor**.

Limites por usuário:

| Limite | Valor | Resposta da API |
| --- | --- | --- |
| Contas | 50 (visitante: 20) | 409 |
| Categorias | 100 | 409 |
| Regras | 200 | 409 |
| Orçamentos, somando todos os meses | 5.000 (visitante: 300) | 409 |
| Metas | 50 | 409 |

### 7. Testar o modo demo

Pare o backend e o frontend, se estiverem rodando (`Ctrl+C` em cada terminal). O perfil `demo` entra no lugar do `dev`: os dois juntos são recusados.

Backend no Windows (PowerShell). O segredo é sorteado a cada vez:

```powershell
cd backend
$env:DB_URL = 'jdbc:postgresql://localhost:5432/cashflow'
$env:DB_USUARIO = 'cashflow'; $env:DB_SENHA = 'cashflow_local'
$env:JWT_SEGREDO = "$(New-Guid)$(New-Guid)"
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=demo"
```

Backend no Linux/macOS:

```sh
cd backend
export DB_URL='jdbc:postgresql://localhost:5432/cashflow'
export DB_USUARIO='cashflow' DB_SENHA='cashflow_local'
export JWT_SEGREDO="$(openssl rand -base64 48)"
sh mvnw spring-boot:run -Dspring-boot.run.profiles=demo
```

O log avisa que falta `CABECALHO_DO_IP`. Na sua máquina, isso é o esperado.

Frontend, em um segundo terminal na pasta do projeto. Windows (PowerShell):

```powershell
cd frontend
$env:VITE_DEMO = 'true'
npm run dev
```

Linux/macOS:

```sh
cd frontend
VITE_DEMO=true npm run dev
```

Abra http://localhost:5173 e clique em **Entrar como visitante**. As variáveis valem só nesses terminais: para voltar ao modo normal, feche os dois e abra outros.

### 8. Alternativa para desenvolvedores: Swagger

1. Com o backend rodando na sua máquina, abra http://localhost:8080/swagger-ui.html.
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
| `SPRING_PROFILES_ACTIVE` | `demo` liga a entrada como visitante | Desligada | Não use com `demo` |
| `CABECALHO_DO_IP` | Cabeçalho em que o proxy põe o IP de quem acessa. Vazio: usa o endereço da conexão | Vazio | Vazio |
| `BANCO_LIMITE_CADASTRO` | Tamanho do banco a partir do qual a API recusa novos cadastros e gravações de quem já tem um | `300MB` | `300MB` |
| `BANCO_LIMITE_VISITANTE` | Tamanho do banco a partir do qual a API recusa novas visitas e gravações de visitantes | `900MB` | `900MB` |

O `JWT_VALIDADE` também define quanto dura uma visita. Só preencha `CABECALHO_DO_IP` atrás de um proxy que sempre sobrescreva esse cabeçalho. Nunca use `X-Forwarded-For`, que pode ser forjado.

Os testes usam `DB_URL_TESTE` no lugar de `DB_URL`, com padrão `jdbc:postgresql://localhost:5432/cashflow_test`. `DB_USUARIO` e `DB_SENHA` também valem para eles.

Frontend:

| Variável | Para que serve | `npm run build` | `npm run dev` |
| --- | --- | --- | --- |
| `VITE_API_URL` | Endereço da API, sem barra no fim | Obrigatória, com `https://` | `http://localhost:8080` |
| `VITE_DEMO` | `true` mostra **Entrar como visitante** | Desligada | Desligada |

Os valores ficam gravados no build. Para mudá-los na sua máquina, copie `frontend/.env.example` para `frontend/.env.local`.

## Rotas da API

Os erros vêm em português, no formato `application/problem+json`. O [Swagger](#8-alternativa-para-desenvolvedores-swagger) mostra os campos de cada rota.

| Método | Rota | Precisa de token |
| --- | --- | --- |
| GET | `/api/saude` | Não |
| POST | `/api/auth/cadastro` | Não |
| POST | `/api/auth/login` | Não |
| POST | `/api/auth/visitante` (só no modo demo) | Não |
| DELETE | `/api/auth/visitante` (só no modo demo) | Sim, de visitante |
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
| GET, POST | `/api/orcamentos` | Sim |
| PUT, DELETE | `/api/orcamentos/{id}` | Sim |
| POST | `/api/orcamentos/copiar` | Sim |
| GET, POST | `/api/metas` | Sim |
| GET, PUT, DELETE | `/api/metas/{id}` | Sim |
| GET | `/api/relatorios/resumo` | Sim |
| GET | `/api/relatorios/gastos-por-categoria` | Sim |
| GET | `/api/relatorios/evolucao` | Sim |
| GET | `/api/relatorios/maiores-estabelecimentos` | Sim |

As três rotas que recebem arquivo usam `multipart/form-data`, com a parte `arquivo` e a parte `dados`, em JSON (opcional na análise). A análise sugere as colunas, a prévia confere sem gravar e a última grava.

Os relatórios e a lista de orçamentos exigem o mês na URL, como em `?mes=2026-11`. A rota de maiores estabelecimentos aceita também `limite`, de 1 a 20 (o padrão é 5).

### Limites de acesso

Quem passa de um destes limites recebe 429, com o tempo de espera em segundos no cabeçalho `Retry-After`:

| O que é contado | Máximo |
| --- | --- |
| Senhas erradas, por e-mail e IP | 10 em 15 minutos |
| Logins, certos ou errados, por IP | 60 em 15 minutos |
| Cadastros | 5 por hora por IP e 200 por hora no total |
| Visitas à demo | 10 por hora por IP e 20 a cada 10 minutos no total |
| Pedidos com token, por usuário | 240 por minuto |

Em IPv6, a contagem é por rede /64, e a rede /48 tem um limite próprio, com o triplo do valor em login e cadastro e 15 por hora nas visitas. Se a API não conseguir identificar o IP de quem acessa, valem só os totais; no login, são 1.000 senhas erradas em 15 minutos.

## Testes

São 1320 testes no backend e 874 no frontend. O GitHub Actions está configurado para rodar todos a cada push na `main` e a cada pull request, e também para montar a imagem Docker e testá-la com 512 MB de memória.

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

- As contagens de tentativas ficam na memória. Quando o servidor reinicia ou dorme, elas voltam a zero.
- Enviar dados bem devagar para prender o servidor é contido só em parte. Cada pedido tem 10 segundos para chegar inteiro (90, se for um arquivo), e cada IP pode ter 10 pedidos com corpo ao mesmo tempo. A API atende 30 no total, então envios lentos de vários endereços juntos ainda podem deixá-la lenta ou sem resposta.
- O espaço do banco tem dois limites, para que o abuso de cadastros não derrube a demo. Com 300 MB no total, a API recusa novos cadastros e gravações de quem já tem um. Com 900 MB, recusa também visitas novas e gravações de visitantes. A resposta é 503, e consultar, entrar com um cadastro e excluir continuam funcionando.
- O tamanho medido é o do banco inteiro. Por isso, muitos dados de visitantes também podem suspender as gravações de quem tem cadastro.
- Excluir dados não reduz o tamanho medido, porque o PostgreSQL guarda o espaço para reusar. Para voltar a gravar, é preciso rodar `VACUUM FULL` no banco ou aumentar o limite.
- O cadastro avisa quando o e-mail já existe, o que revela quem tem conta.
- Quem tem cadastro não consegue excluir a própria conta de usuário pelo app.
- Sem recuperação de senha.
- Sem refresh token: quando o token expira, é preciso entrar de novo.
- Swagger público, sem login.
- Valor, data e conta de uma transação não podem ser editados: apague e lance de novo.
- Uma conta só pode ser apagada quando não tem transações.
- Criar ou alterar uma regra não muda as transações já lançadas: é preciso reaplicar.
- Excluir uma categoria apaga também as regras e os orçamentos dela, de todos os meses.

No painel, nos orçamentos e nas metas:

- **Fatura do cartão contada duas vezes:** se você importar a fatura e também o extrato do banco com o pagamento dela, o gasto entra em dobro, uma vez nas compras e outra no pagamento. Desmarque a linha do pagamento na prévia do extrato. Na fatura, desmarque também a linha do pagamento recebido, que entraria como receita.
- Uma transferência entre as suas contas também conta como despesa em uma e receita na outra.
- Um reembolso ou estorno conta como receita e não diminui o gasto da categoria nem do orçamento.
- Os lugares com maior gasto são agrupados pela descrição, sem diferenciar maiúsculas e acentos. `Mercado Azul` e `Mercado Azul loja 2` aparecem separados.
- O progresso da meta é informado à mão. Ele não acompanha as transações nem o saldo das contas.

Na importação de CSV:

- Um valor sem sinal, com uma coluna separada dizendo se é débito ou crédito (D/C), ainda não é aceito. A tela avisa quando encontra uma coluna assim.
- Datas só em `dd/mm/aaaa` ou `aaaa-mm-dd`. Ano com dois dígitos vira erro na linha.
- Em arquivo separado por vírgula, uma descrição com vírgula sem aspas seguida de um número com centavos (`LOJA, 45.00`) pode ser lida como valor em alguns formatos. Confira os totais da prévia.
- Uma transação apagada volta como nova se o arquivo for importado de novo.
- Sair da tela no meio perde o andamento: é preciso escolher o arquivo de novo.
- O controle de importações simultâneas fica na memória, então vale para cada instância da API.

## Deploy

Banco no Neon, API no Render (com o [Dockerfile](backend/Dockerfile)) e frontend no GitHub Pages. O passo a passo, com as variáveis e os testes de conferência, está em [docs/deploy.md](docs/deploy.md).

<!-- TODO: apague ou atualize este parágrafo depois do primeiro deploy. -->
**Ainda não verificado:** a imagem Docker nunca foi montada, o CI nunca rodou, e nada foi testado no Linux, no Neon nem no Render. Até aqui, os testes rodaram só no Windows.

## Licença

[MIT](LICENSE)
