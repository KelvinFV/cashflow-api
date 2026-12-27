---
name: convencoes-frontend
description: Convenções de código do frontend do CashFlow (estrutura, chamadas à API, formatação de dinheiro e datas, rotas). Use ao escrever ou revisar código em frontend/.
user-invocable: false
---

- TypeScript em modo strict. Pastas: src/api (cliente e tipos), src/pages, src/components, src/hooks.
- Um cliente HTTP em src/api com a base vinda de import.meta.env.VITE_API_URL e o token JWT no cabeçalho. Tipos dos DTOs espelhando o backend.
- Dados do servidor sempre via TanStack Query (useQuery/useMutation), com estados de carregando, erro e vazio em toda tela.
- Dinheiro: a API manda centavos; formate com Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL' }). Datas em pt-BR.
- Rotas com HashRouter (GitHub Pages). base do Vite: /cashflow-api/.
- Gráficos com Recharts. Sem outra biblioteca de UI sem aprovação; CSS simples ou CSS Modules.
- Componentes pequenos; lógica de formatação em funções puras testáveis.
- Acessibilidade básica: labels nos campos, botões com texto, contraste legível.
