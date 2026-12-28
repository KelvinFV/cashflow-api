# Como publicar o CashFlow

**Este guia é opcional.** O app não está publicado e roda localmente, como explica o [README](../README.md#como-rodar). Siga os passos abaixo só se quiser colocar uma demo no ar.

Um passo por vez, na ordem. Cada passo diz o que você deve ver antes de seguir para o próximo.

São três serviços:

| Parte | Onde fica |
| --- | --- |
| Banco de dados | Neon |
| API (backend) | Render |
| Site (frontend) | GitHub Pages |

**Antes de começar, saiba que:**

- **Este roteiro ainda não foi seguido até o fim.** O CI já passou no GitHub, no Linux, e a imagem Docker subiu com 512 MB de memória. Nada foi conferido no Neon, no Render nem no GitHub Pages. Pode aparecer algum problema que não está previsto aqui.
- Os nomes de botões e menus do Neon, do Render e do GitHub podem mudar. Se não achar um nome exato, procure o mais parecido.
- Senhas e segredos vão só no painel do Render. Nunca em um arquivo do projeto, em um commit, em um print ou em um chat.

Tenha um bloco de notas aberto, sem salvar em arquivo, para guardar por alguns minutos os valores que vai copiar.

## 1. Enviar o código e ver o CI

1. No VS Code, abra o **Source Control**, escreva a mensagem, faça o commit e clique em **Sync Changes** (ou **Push**).
2. Abra https://github.com/KelvinFV/cashflow-api/actions.
3. Clique na execução mais nova de **CI**.

**O que você deve ver:** três partes, **Backend**, **Frontend** e **Imagem com 512 MB**, todas com um sinal verde. A última só começa depois do Backend.

Também aparece uma execução chamada **Publicar o site**. Nela, só **Avisar que falta VITE_API_URL** roda, e o resto é pulado, com o aviso "Site não publicado". É o esperado: o endereço da API ainda não existe.

**Se algo ficar vermelho:** pare aqui. Clique na parte vermelha, abra o passo com erro e copie a mensagem. Só siga quando o CI estiver verde.

## 2. Criar o banco no Neon

1. Entre em https://neon.tech e crie uma conta.
2. Crie um projeto:
   - versão do PostgreSQL: **17**;
   - região: a mais próxima da que você vai usar no Render, de preferência a mesma cidade ou o mesmo estado. Veja no Render quais existem antes de escolher, porque a região costuma não poder ser trocada depois.
3. Abra a janela de conexão (**Connect**).
4. Desligue a opção **Connection pooling**. O app precisa da conexão **direta** ([motivo](decisoes.md#espera-máxima-de-2-segundos-por-bloqueio-no-banco)).
5. Mostre a senha e copie o texto da conexão.

**O que você deve ver:** um texto parecido com este (valores fictícios):

```text
postgresql://usuario_ficticio:senha_ficticia@ep-exemplo-123456.us-east-2.aws.neon.tech/cashflow?sslmode=require
```

Confira que o nome do servidor **não** tem `-pooler`. Se tiver, o pooling continua ligado.

O Render precisa desse texto separado em três valores:

| Variável | De onde vem | No exemplo |
| --- | --- | --- |
| `DB_USUARIO` | Entre `//` e o `:` | `usuario_ficticio` |
| `DB_SENHA` | Entre o `:` e o `@` | `senha_ficticia` |
| `DB_URL` | O servidor e o nome do banco, montados como abaixo | Veja abaixo |

A `DB_URL` começa com `jdbc:postgresql://`, segue com o servidor e o nome do banco, e termina com as opções de segurança. Ela **não** leva usuário nem senha:

```text
jdbc:postgresql://ep-exemplo-123456.us-east-2.aws.neon.tech/cashflow?sslmode=verify-full&sslfactory=org.postgresql.ssl.DefaultJavaSSLFactory
```

Troque só `ep-exemplo-123456.us-east-2.aws.neon.tech` pelo seu servidor e `cashflow` pelo nome do seu banco. Descarte tudo o que vier depois do `?` no texto do Neon.

Não é preciso criar tabelas: a API faz isso quando sobe.

## 3. Gerar o segredo dos tokens

Quem conhece esse segredo consegue entrar como qualquer usuário. Abra o PowerShell e cole:

```powershell
$bytes = New-Object byte[] 48
[System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
[Convert]::ToBase64String($bytes) | Set-Clipboard
```

**O que você deve ver:** nada na tela. O segredo foi direto para a área de transferência. Cole no bloco de notas: são 64 letras, números e símbolos.

Não o coloque no repositório nem em um chat. Se ele vazar, gere outro e troque no Render. Quem estiver usando o app terá só de entrar de novo.

## 4. Publicar a API no Render

1. Entre em https://render.com e crie uma conta. Entrar com o GitHub facilita o passo seguinte.
2. Clique em **New > Web Service** e escolha o repositório `cashflow-api`. Se ele não aparecer, autorize o Render a acessá-lo.
3. Preencha:

   | Campo | Valor |
   | --- | --- |
   | Name | `cashflow-api`, ou outro nome livre |
   | Branch | `main` |
   | Region | A mais próxima da do Neon |
   | Root Directory | `backend` |
   | Language ou Runtime | Docker |
   | Instance Type | Free |
   | Health Check Path (pode estar em Advanced) | `/api/saude` |

4. Em **Environment Variables**, crie estas sete variáveis. Os nomes precisam ser idênticos:

   | Nome | Valor |
   | --- | --- |
   | `SPRING_PROFILES_ACTIVE` | `demo` |
   | `DB_URL` | O endereço montado no passo 2 |
   | `DB_USUARIO` | O usuário do passo 2 |
   | `DB_SENHA` | A senha do passo 2 |
   | `JWT_SEGREDO` | O segredo do passo 3 |
   | `CORS_ORIGENS` | `https://kelvinfv.github.io` |
   | `CABECALHO_DO_IP` | `CF-Connecting-IP` |

   Em `CORS_ORIGENS`, não ponha barra no fim nem `/cashflow-api`. Não crie a variável `PORT`: a hospedagem costuma definir sozinha.

5. **Se o Render pedir um cartão, pare.** Não preencha por impulso: decida com calma se quer continuar ou procurar outra hospedagem.
6. Crie o serviço e acompanhe os logs. A primeira montagem baixa tudo do zero e é a mais demorada.

**O que você deve ver:** o serviço como **Live**, e um endereço no topo da página, parecido com `https://cashflow-api-exemplo.onrender.com`. Copie o seu.

7. Abra esse endereço no navegador com `/api/saude` no fim.

**O que você deve ver:** `{"status":"ok"}`.

Agora feche o bloco de notas sem salvar.

**Sobre o plano grátis:** o Render põe o serviço para dormir depois de 15 minutos sem uso e dá 750 horas por mês. O Neon dá 1 GB e 100 horas de processamento por mês. Não use serviços que visitam o site de tempos em tempos para mantê-lo acordado: eles gastam essas horas.

## 5. Publicar o site no GitHub Pages

1. No repositório, abra **Settings > Pages**. Em **Source**, escolha **GitHub Actions**.
2. Abra **Settings > Secrets and variables > Actions** e clique na aba **Variables** (não em Secrets).
3. Clique em **New repository variable**:
   - nome: `VITE_API_URL`;
   - valor: o endereço do Render, com `https://` e **sem barra no fim**. Exemplo: `https://cashflow-api-exemplo.onrender.com`.
4. Abra a aba **Actions**, clique em **Publicar o site**, na lista à esquerda, e depois em **Run workflow**. Mantenha a `main` e confirme.

**O que você deve ver:** **Conferir e montar** e **Publicar no GitHub Pages** em verde. O aviso de que falta a variável agora é pulado.

O endereço da API fica gravado no site. Se ele mudar, corrija a variável e rode **Publicar o site** de novo.

## 6. Conferir

### 6.1. Usar o site

1. Abra https://kelvinfv.github.io/cashflow-api/.
2. Clique em **Entrar como visitante**. Se o servidor estiver dormindo, espere cerca de 1 minuto.
3. Confira o **Painel** e a lista de **Transações**.
4. Clique em **Sair**.

**O que você deve ver:** o painel com dados fictícios e, depois de sair, a tela de entrada.

### 6.2. Testar o limite de tentativas

Estes testes conferem se a API sabe de que endereço vem cada pedido. Isso depende do cabeçalho `CF-Connecting-IP`, e **só dá para saber se ele funciona testando no Render**.

Faça os testes A, B e C em seguida, **em menos de 15 minutos**, porque a contagem recomeça depois disso. Use sempre a mesma janela do PowerShell.

**Preparar.** Troque o endereço da primeira linha pelo seu e cole o bloco:

```powershell
$api = 'https://cashflow-api-exemplo.onrender.com'

function Testar-Login($email, [switch]$Forjar) {
    foreach ($n in 1..11) {
        $cabecalhos = @{}
        if ($Forjar) { $cabecalhos['CF-Connecting-IP'] = "203.0.113.$n" }
        $corpo = @{ email = $email; senha = 'senha-errada' } | ConvertTo-Json
        try {
            $r = Invoke-WebRequest "$api/api/auth/login" -Method Post -Body $corpo -ContentType 'application/json' -Headers $cabecalhos -UseBasicParsing
            $codigo = [int]$r.StatusCode
        } catch {
            if ($_.Exception.Response) { $codigo = [int]$_.Exception.Response.StatusCode } else { $codigo = 'sem resposta' }
        }
        "$n : $codigo"
    }
}

(Invoke-WebRequest "$api/api/saude" -UseBasicParsing -TimeoutSec 120).Content
```

**O que você deve ver:** `{"status":"ok"}`. O servidor está acordado.

**Teste A: 11 senhas erradas.** O e-mail é inventado:

```powershell
$emailA = "teste-a-$(Get-Random)@exemplo.com"
Testar-Login $emailA
"E-mail para o teste C: $emailA"
```

**O que você deve ver:** `401` da 1ª à 10ª tentativa, e `429` na 11ª. Anote o e-mail da última linha.

**Teste B: a mesma coisa, fingindo um IP diferente em cada pedido:**

```powershell
Testar-Login "teste-b-$(Get-Random)@exemplo.com" -Forjar
```

**O que você deve ver:** de novo `401` dez vezes e `429` na 11ª. Isso mostra que o IP falso foi ignorado.

**Teste C: outra rede.** No celular, desligue o Wi-Fi e use os dados móveis. Abra o site e tente entrar com o e-mail anotado no teste A e uma senha qualquer.

**O que você deve ver:** "E-mail ou senha inválidos." É a mensagem do `401`: o celular não foi bloqueado pelas tentativas do computador.

**Se der diferente:**

| O que aconteceu | O que quer dizer | O que fazer |
| --- | --- | --- |
| A: a 11ª deu `401` | A API não reconheceu o IP e está usando só o limite geral, bem maior | Confira o nome e o valor de `CABECALHO_DO_IP` no Render. Procure "O cabeçalho de CABECALHO_DO_IP não veio" nos logs. Se aparecer, o cabeçalho não chega como o esperado |
| B: a 11ª deu `401`, e o A passou | O IP forjado foi aceito, ou o cabeçalho ficou inválido. O limite pode ser contornado | Apague a variável `CABECALHO_DO_IP` no Render e não divulgue a demo até resolver. Sem ela, todos podem parecer ter o mesmo IP, e uma pessoa pode esgotar as tentativas das outras |
| B: `403` em todas | O pedido provavelmente foi recusado antes de chegar à API | O IP falso não entrou, mas anote o resultado para conferir com calma |
| C: o celular recebeu o aviso de muitas tentativas | A API vê as duas redes como um endereço só | Confira se o Wi-Fi estava mesmo desligado. Se estava, confira `CABECALHO_DO_IP`, como no caso A |
| `429` antes da 11ª | Sobraram tentativas de um teste anterior, ou houve muitos logins desta rede | Espere 15 minutos e repita os três testes |
| `503` ou "sem resposta" | O servidor estava acordando ou ocupado | Abra `/api/saude`, espere responder e repita |

### 6.3. Atualizar o README

Com tudo certo, atualize o [README](../README.md): no começo, troque a frase que diz que não há versão online pelo link da demo e avise que a primeira entrada pode levar cerca de 1 minuto. Em **Modo demo** e **Deploy**, atualize o que diz que o app não está publicado. Atualize também os avisos no começo deste arquivo.

### 6.4. Dias depois, olhar o tamanho do banco

Os limites de espaço foram medidos só no PostgreSQL do seu computador. No Neon, o tamanho pode se comportar de outro jeito. Uns dias depois de publicar, e de novo após divulgar a demo:

1. No Neon, abra o **SQL Editor**, escolha o banco do app e rode:

   ```sql
   SELECT pg_size_pretty(pg_database_size(current_database()));
   ```

2. Anote a data e o tamanho.
3. Compare também com o uso de armazenamento que o painel do Neon mostra. Os dois números podem ser diferentes, e o limite do plano segue o do Neon.

**O que você deve ver:** um tamanho bem abaixo de 300 MB, que para de crescer depois de um tempo. Na medição local, com 50 visitantes no pior caso e 300 MB de cadastros, ele parou em 789 MB.

**Se der diferente:** se ele crescer a cada olhada, mesmo com poucas visitas, ou se passar de 300 MB, veja [Banco cheio](#banco-cheio). Não espere chegar a 900 MB.

## 7. Problemas comuns

Quase tudo aparece nos **Logs** do serviço no Render. Antes de mostrar um log a alguém, confira se ele não tem senha.

### A conexão com o banco é recusada por causa do certificado

O log fala em `SSL`, `certificate` ou `verify-full`. No Render, troque tudo o que vem depois do `?` na `DB_URL`:

```text
jdbc:postgresql://ep-exemplo-123456.us-east-2.aws.neon.tech/cashflow?sslmode=require
```

A conexão continua criptografada, mas deixa de conferir se o servidor é mesmo o do Neon. Use só se o `verify-full` falhar.

### O log fala em senha ou autenticação

Confira `DB_USUARIO` e `DB_SENHA`, sem espaços no começo ou no fim. Confira também se a `DB_URL` começa com `jdbc:postgresql://` e não tem usuário nem senha.

### A primeira entrada demora ou falha

A API e o banco dormem, e cada um precisa acordar. Espere 1 minuto e tente de novo. Ao subir, a API insiste por até 1 minuto na conexão com o banco. Se ela parar mesmo assim, use **Manual Deploy** no Render para subir de novo.

### O site abre, mas não fala com o servidor

1. Abra `/api/saude` no endereço do Render. Se não responder, o problema é a API: veja os logs.
2. Se responder, aperte `F12` no site e abra a aba **Console**.
   - Se falar em **CORS**, confira no Render se `CORS_ORIGENS` é exatamente `https://kelvinfv.github.io`.
   - Se falar em **Content Security Policy**, ou mostrar um endereço errado, confira `VITE_API_URL` no GitHub e rode **Publicar o site** de novo.

### "A entrada como visitante não está disponível agora"

O perfil da demo está desligado. Confira no Render se `SPRING_PROFILES_ACTIVE` é `demo`.

### A API não sobe: "Configuração inválida"

A própria mensagem lista o que falta. Sobre o `JWT_SEGREDO`:

- "precisa ter pelo menos 32 bytes": ele foi copiado pela metade. Gere outro, como no passo 3.
- "tem um valor público": você usou um valor que está no repositório. Gere outro.

### Falta de memória

O Render avisa que o serviço passou do limite de memória, ou o log mostra `OutOfMemoryError`, e o serviço reinicia sozinho. O uso medido foi de 415 MB, mas no Windows, então isso pode acontecer. Anote o horário e o que estava sendo feito, e guarde o log: o ajuste é no `backend/Dockerfile`.

### A montagem falha

- **No Render:** confira se o **Root Directory** é `backend` e se o tipo é Docker. Depois, veja se **Imagem com 512 MB** está verde no CI. Se estiver vermelha, o problema é no código, e não no Render.
- **No GitHub Pages:** se a mensagem fala em `VITE_API_URL`, o valor precisa começar com `https://`. Se falha em **Publicar no GitHub Pages**, confira se o **Source** em **Settings > Pages** é **GitHub Actions**.

### Banco cheio

A API para de gravar antes de o banco encher. São dois limites, e a mensagem diz qual foi atingido:

| Mensagem | O que aconteceu | O que ainda funciona |
| --- | --- | --- |
| "Acabou o espaço reservado para quem tem cadastro." | O banco passou de 300 MB (`BANCO_LIMITE_CADASTRO`). Ninguém cria cadastro, e quem já tem não grava | A demo inteira. Quem tem cadastro ainda entra, consulta e exclui |
| "A demonstração está sem espaço para novos dados." | O banco passou de 900 MB (`BANCO_LIMITE_VISITANTE`). Ninguém começa uma visita nem grava nada | Entrar com cadastro, consultar e excluir |

**O primeiro caso não derruba a demo.** Pode ser abuso de cadastros ou muitos dados de visitantes, porque o tamanho é o do banco inteiro. Resolva com calma.

**O segundo é urgente:** falta pouco para o limite de 1 GB do plano.

**Excluir não basta:** o PostgreSQL guarda o espaço vazio para reusar, e o tamanho medido não diminui. Nos dois casos, faça assim:

1. No Neon, abra o **SQL Editor** e veja o tamanho:

   ```sql
   SELECT pg_size_pretty(pg_database_size(current_database()));
   ```

2. Veja quantos usuários há de cada tipo. Muitos com `visitante` igual a `false` indicam abuso de cadastros:

   ```sql
   SELECT visitante, count(*) FROM usuarios GROUP BY visitante;
   ```

3. Devolva o espaço vazio da tabela de transações, que deve ser a maior:

   ```sql
   VACUUM FULL transacoes;
   ```

   Enquanto ele roda, o app não consegue usar as transações. Ele também precisa de espaço livre para trabalhar, então não espere o banco encher até o fim.

4. Repita o comando do item 1. Quando o tamanho fica abaixo do limite, a API volta a gravar em até 30 segundos.

Se não diminuiu, os dados ocupam mesmo esse espaço. Não apague linhas à mão sem ter certeza: não tem volta.

Evite aumentar os limites. Os 600 MB entre um e outro são a reserva dos visitantes: subir só o `BANCO_LIMITE_CADASTRO` diminui essa reserva, e subir o `BANCO_LIMITE_VISITANTE` tira a folga até 1 GB. A conta está em [decisoes.md](decisoes.md#guarda-de-espaço-no-banco-com-dois-limites).
