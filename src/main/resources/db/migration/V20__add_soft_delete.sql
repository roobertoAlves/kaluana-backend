-- Exclusão lógica: a linha continua no banco com deleted_at preenchido.
ALTER TABLE users ADD COLUMN deleted_at TIMESTAMPTZ;
ALTER TABLE tasks ADD COLUMN deleted_at TIMESTAMPTZ;
ALTER TABLE life_events ADD COLUMN deleted_at TIMESTAMPTZ;
ALTER TABLE reminders ADD COLUMN deleted_at TIMESTAMPTZ;
ALTER TABLE trusted_contacts ADD COLUMN deleted_at TIMESTAMPTZ;

-- Vínculo desfeito fica registrado; um novo vínculo entre as mesmas pessoas é permitido.
ALTER TABLE responsible_links ADD COLUMN revoked_at TIMESTAMPTZ;
ALTER TABLE responsible_links DROP CONSTRAINT uk_responsible_links;
CREATE UNIQUE INDEX uk_responsible_links_active
    ON responsible_links (responsible_id, primary_user_id)
    WHERE revoked_at IS NULL;

CREATE INDEX idx_users_deleted_at ON users (deleted_at) WHERE deleted_at IS NOT NULL;

-- Marca a conta cujos dados pessoais já foram anonimizados pelo job diário.
ALTER TABLE users ADD COLUMN anonymized_at TIMESTAMPTZ;
