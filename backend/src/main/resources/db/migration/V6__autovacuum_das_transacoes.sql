-- Visitantes entram e saem o tempo todo, e o espaço das linhas apagadas só é reaproveitado depois do autovacuum. No
-- padrão, ele espera 20% da tabela mudar e trabalha devagar: medido com visitantes no pior caso, o banco cresceu sem
-- parar e passou de 1 GB. Assim ele começa a cada mil linhas mortas, sem pausas, e o tamanho se estabiliza.
ALTER TABLE transacoes SET (
    autovacuum_vacuum_scale_factor = 0,
    autovacuum_vacuum_threshold = 1000,
    autovacuum_vacuum_cost_delay = 0);
