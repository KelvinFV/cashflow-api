# Decisões técnicas

Só entram aqui decisões que já valem no código.

## Isolamento por usuário, com 404

As consultas de contas, categorias, regras, transações, perfis de importação, orçamentos, metas e relatórios filtram pelo usuário do token. Um registro de outro usuário responde 404, igual a um que não existe.

- **Motivo:** um 403 confirmaria que aquele id existe.
- **Custo:** toda consulta nova precisa receber o id do usuário. Esquecer o filtro é uma falha de segurança, por isso há testes para isso.

## Mesmo usuário garantido também no banco

Transações, regras e orçamentos guardam o `usuario_id`, e as chaves estrangeiras são compostas: (`conta_id`, `usuario_id`) e (`categoria_id`, `usuario_id`).

- **Motivo:** mesmo com um erro no código, o banco recusa ligar uma transação ou um orçamento a dados de outro usuário.
- **Custo:** `contas` e `categorias` precisam de uma restrição única a mais, em (`id`, `usuario_id`), e o `usuario_id` se repete nas tabelas.

## PostgreSQL local em vez de Testcontainers

Os testes de integração usam o banco `cashflow_test` no PostgreSQL instalado na máquina.

- **Motivo:** Docker e imagens ocupam muito disco. Ainda assim, os testes rodam no mesmo banco da aplicação, não em um substituto em memória.
- **Custo:** é preciso instalar o PostgreSQL e criar o banco à mão. Os testes limpam as tabelas e se recusam a fazer isso em um banco com outro nome.

## Perfil dev só pelo spring-boot:run

O `pom.xml` ativa o perfil `dev` apenas no `spring-boot:run`. O jar sobe sem perfil e para logo no início se faltar `DB_URL`, `DB_USUARIO`, `DB_SENHA` ou `JWT_SEGREDO`, ou se o segredo tiver menos de 32 bytes.

- **Motivo:** desenvolver sem configurar nada e nunca usar em produção a senha ou o segredo de desenvolvimento por engano.
- **Custo:** para rodar o jar na própria máquina, é preciso definir as variáveis.

## JWT HS256 de 1 hora, com o resource server do Spring

A mesma aplicação emite e valida o token, com um segredo compartilhado. A validade padrão é de 1 hora.

- **Motivo:** o Spring Security já assina e valida JWT, sem biblioteca extra. A API não guarda sessão.
- **Custo:** não há refresh token nem como cancelar um token antes de ele expirar. Quem tiver o segredo consegue emitir tokens.

## Senha de até 72 bytes

O cadastro recusa senhas acima de 72 bytes, e o login nunca as aceita.

- **Motivo:** o BCrypt só considera os primeiros 72 bytes. Sem o limite, senhas diferentes com o mesmo começo seriam equivalentes.
- **Custo:** frases muito longas não são aceitas. O limite é em bytes, então letras acentuadas e emojis contam mais.

## BCrypt fora da transação

Os métodos de cadastro e login não abrem transação. No cadastro, o BCrypt é calculado antes, e a classe `GravacaoDeUsuario` abre uma transação curta que grava o usuário e as categorias padrão juntos: ou grava tudo, ou nada.

- **Motivo:** o BCrypt é lento de propósito e não deve segurar uma conexão do banco enquanto calcula.
- **Custo:** uma classe a mais, porque o `@Transactional` do Spring não vale em chamadas dentro da mesma classe.

## Conflitos decididos pela restrição única do banco

E-mail, nome de conta, nome de categoria e orçamento da mesma categoria no mesmo mês, quando repetidos, respondem 409. Quem decide é a restrição única do banco, identificada pelo nome que o driver do PostgreSQL informa. O cadastro também consulta o e-mail antes, para evitar o cálculo do BCrypt, mas essa consulta não é a garantia.

- **Motivo:** duas requisições simultâneas passariam por uma checagem feita só no código. O nome vem de um campo próprio do erro porque o texto da mensagem muda com o idioma do servidor.
- **Custo:** o código depende do driver do PostgreSQL e dos nomes das restrições nas migrations.

O driver também está configurado com `logServerErrorDetail: false`. Sem isso, o PostgreSQL inclui no erro o valor repetido (o e-mail, por exemplo), e ele iria para o log. O custo é ter menos detalhe para investigar um erro de banco.

## Dinheiro em centavos

Valores são inteiros em centavos (`long` em Java, `BIGINT` no banco). Negativo é despesa, positivo é receita, e zero é recusado.

- **Motivo:** `double` não representa centavos com exatidão e acumularia erro nas somas.
- **Custo:** quem usa a API precisa converter para reais ao mostrar. Um valor com casas decimais, como `10.5`, é recusado em vez de arredondado.

## Regras por "contém", com prioridade

Uma regra casa quando a descrição contém o texto dela. Os dois são comparados em maiúsculas, sem acento e com espaços simples. Vale a regra de menor prioridade; no empate, a mais antiga. Na reaplicação, basta casar na descrição original ou na atual.

- **Motivo:** é fácil de entender e cobre descrições de extrato, que variam em maiúsculas e acentos. Olhar as duas descrições permite renomear uma transação sem perder a regra que já casava.
- **Custo:** um texto curto pode casar onde não devia. Os textos normalizados ficam gravados, então mudar a normalização exige recalcular essas colunas.

## Reaplicação em um único UPDATE

`POST /api/regras/reaplicar` recategoriza as transações do usuário com um só comando no banco. Ele não toca no que foi categorizado à mão, inclusive "Sem categoria". Transações em que nenhuma regra casa ficam como estão.

- **Motivo:** não é preciso carregar as transações em Java. O `UPDATE` confere de novo se a categoria é manual, então uma edição simultânea não é sobrescrita.
- **Custo:** a comparação existe em Java (no lançamento) e em SQL (na reaplicação). As duas precisam mudar juntas, e um teste confere se escolhem a mesma categoria.

## Limites na reaplicação e nas regras

Cada usuário pode ter até 200 regras. Só uma reaplicação por usuário roda de cada vez (a segunda recebe 409), e ela é cancelada, sem alterar nada, se passar de 10 segundos (503).

- **Motivo:** a reaplicação compara cada transação com cada regra. Sem limites, um único usuário poderia ocupar todas as conexões do banco e derrubar a API para os outros.
- **Custo:** quem precisar de mais de 200 regras terá de juntar ou excluir algumas.

## Espera máxima de 2 segundos por bloqueio no banco

Toda conexão da API é aberta com `lock_timeout` de 2 segundos. Quem espera mais que isso por um bloqueio recebe 409. As migrations têm 30 segundos, definidos em `beforeEachMigrate.sql`.

- **Motivo:** quem espera também ocupa uma conexão. Sem o limite, várias escritas paradas atrás de uma reaplicação de regras poderiam esgotar as conexões da API.
- **Custo:** uma escrita feita durante uma reaplicação demorada pode falhar, e é preciso tentar de novo. O limite vale para cada bloqueio, não para a requisição inteira. Ele fica na sessão do banco, então o deploy precisa da conexão direta, e não de um pooler em modo transação, que troca de sessão entre uma transação e outra.

## Descrição original guardada

A transação guarda a descrição do lançamento, que nunca muda, além da atual, que pode ser editada.

- **Motivo:** a importação de CSV reconhece uma transação repetida mesmo depois de ela ser renomeada.
- **Custo:** o texto fica gravado duas vezes, e cada um tem também a versão normalizada.

## Prévia sem guardar o arquivo

A prévia lê o CSV, mostra a situação de cada linha e não grava nada, nem o arquivo. Na confirmação, a tela envia o arquivo de novo, e a API refaz a leitura e a conferência. Ela grava as linhas novas que a pessoa não desmarcou, em uma transação só: ou todas, ou nenhuma.

- **Motivo:** um extrato é um dado sensível, e guardá-lo exigiria prazo e limpeza. Além disso, os dados podem mudar entre a prévia e a confirmação, e a API não deve confiar no resultado que o navegador devolve.
- **Custo:** o arquivo é enviado e lido mais de uma vez. O total gravado pode ser diferente do que a prévia mostrou, e a tela explica a diferença.

## Duplicatas por contagem

Dentro de uma conta, duas transações são iguais quando têm a mesma data, o mesmo valor e a mesma descrição original normalizada. Se o banco já tem N iguais, as N primeiras do arquivo são duplicadas e as outras são novas.

O índice que atende essa busca não é único, porque duas compras iguais no mesmo dia são legítimas.

- **Motivo:** dois cafés do mesmo preço no mesmo dia entram os dois, e importar o arquivo de novo não repete nenhum.
- **Custo:** só conta o que está gravado. Uma transação apagada volta como nova na próxima importação, e o que o banco escrever com outra descrição não é reconhecido. Sem índice único, quem evita a repetição entre importações simultâneas é o [bloqueio da conta](#bloqueio-da-conta-e-vagas-em-memória).

## Perfil reconhecido só pelo cabeçalho igual

O perfil guarda as colunas escolhidas e o cabeçalho do arquivo. Ele só é sugerido para um arquivo com o mesmo separador e os mesmos nomes de coluna, na mesma ordem, sem diferenciar maiúsculas e acentos. Se dois perfis servirem com colunas ou opções diferentes, nenhum é sugerido.

- **Motivo:** conseguir ler as linhas não prova que o perfil é o certo. O de outro banco poderia ler o saldo no lugar do valor, ou trocar os sinais, sem nenhum erro.
- **Custo:** se o banco mudar o nome de uma coluna, o perfil deixa de ser sugerido. Em arquivos sem cabeçalho, é preciso escolher o perfil na lista.

## Linha duvidosa vira erro, não palpite

A API recusa a linha, com o motivo, quando há mais de uma leitura possível. Exemplos: ano com dois dígitos, valor que parece partido pela vírgula dos centavos, colunas a mais que o cabeçalho, débito e crédito preenchidos juntos e débito com sinal diferente da maioria. As outras linhas seguem normalmente.

Em arquivo separado por vírgula, `-12,50` sem aspas vira dois campos, e o valor lido seria R$ 12,00. Por isso a quantidade de colunas de cada linha é comparada com a do cabeçalho ou, sem ele, com a da maioria. Quando `-12,5` pode ser tanto R$ 12,50 quanto valor 12 e saldo 5, a linha chega com aviso e desmarcada na tela, para a pessoa decidir.

Linhas que começam com "saldo" ou "total" podem ser transações, então não são erro: vêm com aviso e desmarcadas na tela.

- **Motivo:** um valor errado gravado em silêncio é pior que uma linha a menos, que aparece na prévia.
- **Custo:** algumas linhas corretas são recusadas e precisam ser lançadas à mão.

## Bloqueio da conta e vagas em memória

A gravação bloqueia a conta no banco antes de procurar duplicatas. Outra importação na mesma conta espera e depois já encontra as transações gravadas. Lançamentos manuais não esperam.

Antes disso, a API limita o trabalho em memória: uma importação por usuário (a segunda recebe 409) e quatro arquivos ao mesmo tempo no servidor, contando análises e prévias (o quinto recebe 503).

- **Motivo:** o bloqueio garante que nada se repita. As vagas protegem a memória e as conexões, porque quem não consegue uma é recusado na hora, sem esperar pelo banco.
- **Custo:** as vagas valem por instância. Com mais de uma, um usuário poderia ter duas importações simultâneas, mas o bloqueio da conta continuaria evitando a repetição.

## Busca de duplicatas com LATERAL

Uma única consulta procura todas as linhas do arquivo. As linhas viram uma tabela com `unnest`, e o `LATERAL` faz uma busca no índice para cada uma.

- **Motivo:** o tempo é previsível. Com 5.000 linhas, em sete cenários, a consulta levou até 0,11 s. Um `JOIN` foi parecido em quase todos, mas levou de 3,7 a 84 s com um plano genérico e estatísticas de quando a tabela estava vazia, porque o PostgreSQL comparou todas as linhas entre si.
- **Custo:** o SQL é mais longo e específico do PostgreSQL. Os tempos servem para comparar as duas formas, não como garantia.

## Limites pensados para 512 MB

O servidor planejado tem 512 MB de memória. Por isso:

- o arquivo vai até 1 MB e 5.000 linhas de dados;
- o arquivo enviado fica só na memória, nunca em um arquivo temporário;
- o Tomcat atende até 30 requisições ao mesmo tempo, em vez das 200 do padrão;
- cada usuário tem até 50 perfis e 50.000 transações.

- **Motivo:** um CSV ocupa bem mais memória depois de separado em campos, e poucos envios simultâneos poderiam derrubar a API. O teto de transações protege o espaço do banco.
- **Custo:** um extrato maior precisa ser dividido. O teto de transações não é exato: um lançamento manual durante uma importação pode passar dele em algumas unidades.

## Relatórios somados em SQL, média em Java

O banco soma os valores e agrupa por mês, categoria ou descrição. O Java recebe os totais prontos e calcula só a média e a variação, com `BigDecimal`. A média é arredondada ao centavo.

- **Motivo:** não é preciso carregar milhares de transações em Java para somar. A média é uma divisão, e o `BigDecimal` deixa o arredondamento explícito e fácil de testar.
- **Custo:** o SQL é específico do PostgreSQL e precisa de testes com o banco de verdade.

## REPEATABLE READ nos relatórios

Todas as consultas de um mesmo relatório veem os dados do mesmo instante.

- **Motivo:** o resumo conta os meses da média em uma consulta e soma os valores em outra. Se uma importação terminasse entre as duas, a média sairia errada.
- **Custo:** vale para cada relatório, não para o painel inteiro. Os blocos do painel são requisições separadas e podem ver momentos diferentes.

## Mês como intervalo semiaberto, com o índice que já existia

As consultas por mês usam `data >= primeiro dia` e `data < primeiro dia do mês seguinte`. Nenhuma função é aplicada à coluna `data` no filtro.

- **Motivo:** não é preciso saber o último dia do mês, e o índice de transações por usuário e data atende a busca. Medido com 200 mil transações, os relatórios responderam em 28 a 44 ms. Um índice de cobertura também foi medido e não compensou, então nenhum foi criado.
- **Custo:** cada relatório soma as transações do período a cada pedido, sem totais guardados. Os tempos servem de referência, não de garantia para o servidor.

## Média só a partir da primeira transação

A comparação usa os três meses anteriores, mas só os que vêm a partir do mês da primeira transação do usuário. Depois dela, um mês sem gasto conta como zero. Sem nenhum mês anterior, não há média.

- **Motivo:** quem começou a usar o app há um mês teria a média dividida por três, e qualquer gasto pareceria alto.
- **Custo:** se a primeira transação for no fim do mês, esse mês incompleto entra na média e a puxa para baixo.

## Tempo máximo de 5 segundos nos relatórios

Cada consulta de relatório é cancelada se passar de 5 segundos, e a resposta é 503.

- **Motivo:** o painel faz vários pedidos ao mesmo tempo. Consultas lentas poderiam ocupar todas as conexões do banco.
- **Custo:** o limite vale para cada consulta, não para a requisição inteira. A lista de orçamentos, que também soma transações, não tem esse limite.

## Cópia de orçamentos: tudo ou nada

Copiar os orçamentos do mês anterior grava só as categorias que ainda não têm orçamento no mês. Se a cópia passar do limite de 5.000, nada é gravado e a resposta é 409.

- **Motivo:** repetir a cópia não duplica nem altera o que já existe. Parar no meio deixaria o mês incompleto, sem dizer o que faltou.
- **Custo:** perto do limite, é preciso excluir orçamentos antigos antes de copiar.

## Limites por usuário, com a linha do usuário como bloqueio

Cada usuário pode ter até 100 categorias, 200 regras, 50 perfis de importação, 5.000 orçamentos e 50 metas. Antes de contar e gravar, a API bloqueia a linha do usuário no banco. Outra criação do mesmo usuário espera a primeira terminar.

- **Motivo:** sem limites, um único usuário poderia encher o banco. Sem o bloqueio, duas criações simultâneas contariam os mesmos registros e passariam do limite. A linha do usuário sempre existe, mesmo quando ele ainda não tem nenhum registro.
- **Custo:** as criações de um mesmo usuário acontecem uma de cada vez. O bloqueio do usuário precisa vir sempre antes do das categorias, para não haver deadlock. O limite de transações não usa esse bloqueio e, por isso, [não é exato](#limites-pensados-para-512-mb).

## "Sem categoria" é ausência de categoria

Uma transação sem categoria tem `categoria_id` nulo. Não existe uma categoria com esse nome, e a API recusa criar uma.

- **Motivo:** uma linha especial precisaria de proteção contra renomear e excluir, em cada usuário.
- **Custo:** consultas e telas precisam tratar o nulo, e a listagem tem um filtro próprio, `semCategoria`.

## Excluir categoria solta as transações; excluir conta em uso, não

Excluir uma categoria deixa as transações dela sem categoria e apaga as regras e os orçamentos dela. As transações soltas voltam a aceitar regras, mesmo as que tinham sido categorizadas à mão. Já uma conta com transações não pode ser excluída: a resposta é 409.

- **Motivo:** a categoria é só uma classificação, e a transação continua válida sem ela. Sem a conta, o histórico se perderia.
- **Custo:** excluir uma categoria não tem volta. Para excluir uma conta em uso, é preciso antes excluir as transações dela, uma a uma.

## Edição sem controle de versão

Na API, a edição substitui a descrição e a categoria. Com dados antigos, ela pode trocar por "Sem categoria" uma categoria que as regras acabaram de atribuir. Para evitar isso, a tela busca a categoria atual logo antes de salvar, quando a pessoa não mexeu nela.

- **Motivo:** o app é de uso individual, e essa coincidência é rara. A alternativa seria um controle de versão, com 409 quando os dados estivessem desatualizados.
- **Custo:** sobra um intervalo curto entre buscar e salvar. Se acontecer, não há aviso, e é preciso escolher a categoria de novo.

## Listagens sem paginação, menos a de transações

As listagens de contas, categorias, regras, perfis de importação e metas devolvem tudo o que o usuário tem. A de orçamentos devolve um mês por vez, com no máximo um por categoria. A de transações é paginada.

- **Motivo:** uma pessoa costuma ter poucos itens desses, e a resposta fica mais simples. Transações se acumulam com o tempo.
- **Custo:** não há limite de contas por usuário, então essa resposta cresce com elas. As outras têm o tamanho contido pelos [limites por usuário](#limites-por-usuário-com-a-linha-do-usuário-como-bloqueio).

## Limite de 64 KB no corpo das requisições

Um filtro recusa com 413 qualquer corpo acima de 64 KB. Ele fica depois do CORS e antes da autenticação, e conta os bytes recebidos, porque o `Content-Length` pode não vir.

A exceção são as três rotas que recebem CSV. O corpo delas só é lido depois da autenticação, com até 1 MB para o arquivo e 64 KB para cada uma das outras partes. As demais rotas não aceitam `multipart`.

- **Motivo:** as rotas de cadastro e login são públicas. Sem o limite, qualquer pessoa poderia mandar corpos enormes e ocupar a memória.
- **Custo:** até 64 KB de cada requisição ficam em memória. Uma rota nova que receba arquivo precisa entrar também na lista de `EnvioDeArquivo`.

## Token em sessionStorage

O frontend guarda o token e os dados do usuário no `sessionStorage` do navegador.

- **Motivo:** a sessão resiste a recarregar a página e some ao fechar a aba.
- **Custo:** um ataque de XSS poderia ler o token. Além disso, projetos publicados no mesmo domínio `github.io` compartilham a origem, então o código de outro projeto aberto na mesma aba também poderia lê-lo.

## HashRouter e base /cashflow-api/

As rotas das telas ficam depois do `#`, e o Vite gera os arquivos para o caminho `/cashflow-api/`.

- **Motivo:** o GitHub Pages, destino planejado, publica o projeto em uma subpasta e só serve arquivos. Sem o `#`, recarregar uma tela interna daria 404.
- **Custo:** os endereços ficam menos limpos, e a base precisa mudar se o repositório mudar de nome.

## CSS próprio, sem biblioteca de interface

O visual fica em cinco arquivos, em `frontend/src/estilos`. A exceção são os gráficos, que usam o Recharts.

- **Motivo:** são poucas telas e componentes. Há menos dependências para atualizar e controle total do visual.
- **Custo:** diálogos, formulários, acessibilidade e adaptação ao celular são responsabilidade do projeto.

## Gráficos carregados só no painel

O código dos gráficos fica em um arquivo separado, de cerca de 121 kB, que o navegador só baixa ao abrir o painel.

- **Motivo:** as telas de login e cadastro e as outras páginas não precisam esperar por ele.
- **Custo:** o arquivo pode falhar sozinho, por exemplo depois de uma versão nova do site. Nesse caso, o painel mostra os números e oferece tentar de novo ou recarregar a página.

## Os números dos gráficos também em texto

Os gráficos ficam escondidos do leitor de tela. A evolução mensal tem uma tabela com os mesmos números, e os gastos por categoria têm uma lista ao lado.

- **Motivo:** um gráfico não diz muito a quem usa leitor de tela. A tabela e a lista servem também a quem quer os valores exatos.
- **Custo:** cada gráfico novo precisa de um equivalente em texto.

## Azul e carmim nos gráficos, em vez de verde e vermelho

No gráfico de evolução, a receita é azul e a despesa é carmim.

- **Motivo:** verde e vermelho se confundem nos tipos mais comuns de daltonismo. Azul e carmim continuam distintos.
- **Custo:** o verde e o vermelho seguem nos valores escritos, em que o texto já diz o que é receita e o que é despesa. São duas paletas para manter, nos temas claro e escuro.

## Reais convertidos para centavos como texto

A tela lê `25,90` ou `1.234,56` como texto e junta os dígitos em centavos inteiros, sem passar por número decimal. A divisão por 100 só acontece ao exibir.

- **Motivo:** ponto flutuante pode errar um centavo na conversão.
- **Custo:** o formato aceito é estrito. Centavos só com vírgula: `25.90` é recusado, com uma mensagem que mostra o formato certo.

## Subagentes do Claude Code com papéis separados

O projeto é desenvolvido com o Claude Code. Os papéis ficam em [.claude/agents](../.claude/agents): backend, frontend, testes, revisão de código, revisão de segurança e documentação.

- **Motivo:** cada agente recebe só as instruções do seu papel. Os revisores não têm ferramentas de edição, então apontam problemas sem alterar o código.
- **Custo:** são mais arquivos para manter, e cada etapa tem mais passos.
