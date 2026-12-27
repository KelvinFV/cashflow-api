---
name: checklist-seguranca
description: Checklist de segurança do CashFlow (isolamento, autenticação, upload, SQL, CORS, segredos, modo demo). Use ao revisar mudanças de segurança.
user-invocable: false
---

- Isolamento: todo acesso a dado de usuário filtra pelo id do usuário do token, nunca por um id vindo do corpo ou da URL sozinho. Recurso de outro usuário devolve 404.
- Senhas com BCrypt; nunca registradas em log nem devolvidas.
- JWT: segredo só por variável de ambiente, expiração curta, algoritmo fixo, assinatura sempre validada.
- Upload: limite de tamanho e de linhas, só texto CSV, não confiar no nome do arquivo, encoding tratado, erro de uma linha não expõe detalhes internos.
- SQL nativo com parâmetros, nada de concatenação.
- Exportação para CSV (se existir): células que começam com =, +, - ou @ são escapadas.
- CORS liberado só para https://kelvinfv.github.io e localhost.
- Respostas de erro sem stack trace; logs sem descrições ou valores de transações.
- Login de visitante só existe no perfil demo e só acessa o usuário visitante.
- Nenhum segredo, .env ou extrato real no repositório.
