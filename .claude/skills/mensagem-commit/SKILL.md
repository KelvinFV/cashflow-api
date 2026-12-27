---
name: mensagem-commit
description: Monta a mensagem de commit para o Kelvin colar no Source Control do VS Code ao fim de cada etapa. Use quando uma etapa terminar ou quando pedirem a mensagem de commit. Nunca executa o commit.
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
3. O Kelvin faz o commit pelo Source Control do VS Code, não pelo terminal. Não entregue comandos git.
4. Prefira um commit por etapa. Só separe quando os assuntos forem mesmo diferentes; nesse caso, diga quais arquivos ou pastas ele deve preparar (botão +) antes de cada commit.
5. Avise se aparecer na lista algo que não deve ir para o repositório: extratos/, .env ou arquivos gerados (target/, node_modules/, dist/).
6. Entregue cada mensagem num bloco próprio, pronta para colar na caixa "Message": assunto na primeira linha, linha em branco e corpo.

~~~text
feat(importacao): adiciona prévia com detecção de duplicatas

Compara ocorrências por impressão digital para aceitar compras iguais no mesmo dia.
~~~

Depois do bloco, escreva uma linha dizendo o que entra em cada commit.
