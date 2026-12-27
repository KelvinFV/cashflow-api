-- O Flyway roda isto antes de cada migration, na mesma transação dela. Uma migration pode precisar esperar mais que
-- os 2 s das requisições (veja application.yml), por exemplo por uma reaplicação de regras, que dura até 10 s.
-- O "local" impede que o limite maior fique na conexão, que volta para o pool.
set local lock_timeout = '30s';
