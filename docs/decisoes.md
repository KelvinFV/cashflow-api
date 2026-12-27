# Decisões técnicas

Só entram aqui decisões que já valem no código. As que ainda não foram implementadas estão em [Planejadas](#planejadas).

## Isolamento por usuário, com 404

As consultas de contas, categorias, regras e transações filtram pelo usuário do token. Um registro de outro usuário responde 404, igual a um que não existe.

- **Motivo:** um 403 confirmaria que aquele id existe.
- **Custo:** toda consulta nova precisa receber o id do usuário. Esquecer o filtro é uma falha de segurança, por isso há testes para isso.

## Mesmo usuário garantido também no banco

Transações e regras guardam o `usuario_id`, e as chaves estrangeiras são compostas: (`conta_id`, `usuario_id`) e (`categoria_id`, `usuario_id`).

- **Motivo:** mesmo com um erro no código, o banco recusa ligar uma transação à conta ou à categoria de outro usuário.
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

E-mail, nome de conta e nome de categoria repetidos respondem 409. Quem decide é a restrição única do banco, identificada pelo nome que o driver do PostgreSQL informa. O cadastro também consulta o e-mail antes, para evitar o cálculo do BCrypt, mas essa consulta não é a garantia.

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

## Descrição original guardada

A transação guarda a descrição do lançamento, que nunca muda, além da atual, que pode ser editada.

- **Motivo:** a importação de CSV, ainda planejada, vai precisar reconhecer uma transação repetida mesmo depois de ela ser renomeada.
- **Custo:** o texto fica gravado duas vezes, e cada um tem também a versão normalizada.

## "Sem categoria" é ausência de categoria

Uma transação sem categoria tem `categoria_id` nulo. Não existe uma categoria com esse nome, e a API recusa criar uma.

- **Motivo:** uma linha especial precisaria de proteção contra renomear e excluir, em cada usuário.
- **Custo:** consultas e telas precisam tratar o nulo, e a listagem tem um filtro próprio, `semCategoria`.

## Excluir categoria solta as transações; excluir conta em uso, não

Excluir uma categoria deixa as transações dela sem categoria e apaga as regras dela. As transações soltas voltam a aceitar regras, mesmo as que tinham sido categorizadas à mão. Já uma conta com transações não pode ser excluída: a resposta é 409.

- **Motivo:** a categoria é só uma classificação, e a transação continua válida sem ela. Sem a conta, o histórico se perderia.
- **Custo:** excluir uma categoria não tem volta. E, como ainda não há exclusão de transações, uma conta que já tem alguma não pode mais ser excluída.

## Edição sem controle de versão

A edição substitui a descrição e a categoria. Se a tela estiver com dados antigos, salvar pode trocar por "Sem categoria" uma categoria que as regras acabaram de atribuir, e essa escolha passa a contar como manual.

- **Motivo:** o app é de uso individual, e essa coincidência é rara. A alternativa seria um controle de versão, com 409 quando os dados estivessem desatualizados.
- **Custo:** quando acontece, não há aviso, e é preciso escolher a categoria de novo.

## Listagens sem paginação, menos a de transações

As listagens de contas, categorias e regras devolvem tudo o que o usuário tem. A de transações é paginada.

- **Motivo:** uma pessoa costuma ter poucas contas, categorias e regras, e a resposta fica mais simples. Transações se acumulam com o tempo.
- **Custo:** não há limite de contas nem de categorias por usuário, então essas respostas crescem com elas. As regras vão até 200.

## Limite de 64 KB no corpo das requisições

Um filtro recusa com 413 qualquer corpo acima de 64 KB. Ele fica depois do CORS e antes da autenticação, e conta os bytes recebidos, porque o `Content-Length` pode não vir.

- **Motivo:** as rotas de cadastro e login são públicas. Sem o limite, qualquer pessoa poderia mandar corpos enormes e ocupar a memória.
- **Custo:** até 64 KB de cada requisição ficam em memória. A importação de CSV vai precisar de um limite próprio.

## Subagentes do Claude Code com papéis separados

O projeto é desenvolvido com o Claude Code. Os papéis ficam em [.claude/agents](../.claude/agents): backend, frontend, testes, revisão de código, revisão de segurança e documentação.

- **Motivo:** cada agente recebe só as instruções do seu papel. Os revisores não têm ferramentas de edição, então apontam problemas sem alterar o código.
- **Custo:** são mais arquivos para manter, e cada etapa tem mais passos.

## Planejadas

Decididas, mas ainda não implementadas:

- **Deduplicação:** importar o mesmo extrato de novo não deve gravar transações repetidas.
- **SQL nos relatórios:** os totais serão calculados no banco, não em Java.
