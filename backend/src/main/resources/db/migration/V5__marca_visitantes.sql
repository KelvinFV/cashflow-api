-- Visitantes são usuários temporários do modo demo, com dados de exemplo. A limpeza só apaga quem tem esta marca.
-- A senha '!' não é um hash BCrypt, então nenhuma senha confere com ela.
ALTER TABLE usuarios ADD COLUMN visitante BOOLEAN NOT NULL DEFAULT false;
ALTER TABLE usuarios ADD CONSTRAINT ck_usuarios_visitante
    CHECK (NOT visitante OR (senha_hash = '!' AND email LIKE '%.invalid'));

CREATE INDEX idx_usuarios_visitantes ON usuarios (criado_em) WHERE visitante;
