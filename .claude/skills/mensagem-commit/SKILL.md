---
name: mensagem-commit
description: Monta a mensagem de commit e os comandos git para o Kelvin copiar ao fim de cada etapa. Use quando uma etapa terminar ou quando pedirem a mensagem de commit. Nunca executa o commit.
allowed-tools: Bash(git status *), Bash(git diff *)
---

## Estado atual
!`git status --short`
!`git diff --stat`

## Instruções
Você NÃO roda git add, git commit nem git push. Só escreve o texto.

1. Agrupe as mudanças acima por assunto. Se houver assuntos diferentes (por exemplo código e configuração de CI), proponha um commit para cada.
2. Para cada commit, use Conventional Commits em português:
   - tipo: feat, fix, test, docs, refactor, chore, ci ou build
   - escopo: o módulo (importacao, auth, frontend, ci...)
   - assunto no presente, minúsculo, até 72 caracteres: "feat(importacao): adiciona prévia com detecção de duplicatas"
   - corpo opcional com 2 a 4 linhas dizendo o que mudou e por quê
3. Liste os arquivos um a um no git add. Nunca use git add . nem git add -A. Nunca inclua nada de extratos/, .env ou arquivos gerados (target/, node_modules/, dist/).
4. Entregue assim, pronto para colar no PowerShell, na ordem em que devem ser rodados:

~~~powershell
git add backend/src/main/java/... backend/src/test/java/...
git commit -m "feat(importacao): adiciona prévia com detecção de duplicatas" -m "Compara ocorrências por impressão digital para aceitar compras iguais no mesmo dia."
~~~

Depois do bloco, escreva uma linha dizendo o que entrou em cada commit.
