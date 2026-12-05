-- Foto de perfil (arquivo no volume "uploads") e data de nascimento (regras para menores).
ALTER TABLE users
    ADD COLUMN avatar_path VARCHAR(80),
    ADD COLUMN avatar_updated_at TIMESTAMPTZ,
    ADD COLUMN birth_date DATE;
