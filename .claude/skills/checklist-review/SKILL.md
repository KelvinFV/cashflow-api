---
name: checklist-review
description: Checklist de revisão de código do CashFlow. Use ao revisar uma mudança antes do commit.
user-invocable: false
---

Backend
- A regra de negócio está certa, inclusive nos limites (zero, negativo, lista vazia, último dia do mês)?
- Dinheiro sem double; arredondamento explícito onde houver divisão.
- @Transactional onde várias gravações precisam andar juntas.
- Consultas sem N+1; listagens paginadas.
- Validação de entrada e erros em ProblemDetail.
- Repository filtrando por usuário.
- Código duplicado, nomes confusos, métodos longos demais.
- Migration nova em vez de editar uma antiga.

Frontend
- Estados de carregando, erro e vazio.
- Tipos sem any; campos batendo com o DTO do backend.
- Formatação de dinheiro e data pelo utilitário comum.
- Chaves estáveis em listas; nada de efeito desnecessário.

Testes
- A mudança tem teste que falharia se a regra quebrasse?
- Algum teste foi desativado ou enfraquecido?
