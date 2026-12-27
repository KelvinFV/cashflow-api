# Decisões técnicas

Só entram aqui decisões que já valem no código. As que ainda não foram implementadas estão em [Planejadas](#planejadas).

## Isolamento por usuário, com 404

As consultas de contas filtram pelo usuário do token. Conta de outro usuário responde 404, igual a uma conta que não existe.

- **Motivo:** um 403 confirmaria que aquele id existe.
- **Custo:** toda consulta nova precisa receber o id do usuário. Esquecer o filtro é uma falha de segurança, por isso há testes para isso.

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

## Cadastro e login sem @Transactional

Os dois métodos não abrem transação própria. Cada um faz no máximo uma escrita.

- **Motivo:** o BCrypt é lento de propósito e não deve segurar uma conexão do banco enquanto calcula.
- **Custo:** se o cadastro passar a gravar mais de uma coisa, será preciso criar uma transação só para as escritas.

## Conflitos decididos pela restrição única do banco

E-mail repetido e nome de conta repetido respondem 409. Quem decide é a restrição única do banco, identificada pelo nome que o driver do PostgreSQL informa. O cadastro também consulta o e-mail antes, para evitar o cálculo do BCrypt, mas essa consulta não é a garantia.

- **Motivo:** duas requisições simultâneas passariam por uma checagem feita só no código. O nome vem de um campo próprio do erro porque o texto da mensagem muda com o idioma do servidor.
- **Custo:** o código depende do driver do PostgreSQL e dos nomes das restrições nas migrations.

O driver também está configurado com `logServerErrorDetail: false`. Sem isso, o PostgreSQL inclui no erro o valor repetido (o e-mail, por exemplo), e ele iria para o log. O custo é ter menos detalhe para investigar um erro de banco.

## Listagem de contas sem paginação

`GET /api/contas` devolve todas as contas do usuário, em ordem de nome.

- **Motivo:** uma pessoa costuma ter poucas contas, e a resposta fica mais simples.
- **Custo:** não há limite de contas por usuário, então a resposta cresce com elas.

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

- **Dinheiro em centavos:** valores em número inteiro, nunca em `double`.
- **Deduplicação:** importar o mesmo extrato de novo não deve gravar transações repetidas.
- **SQL nos relatórios:** os totais serão calculados no banco, não em Java.
