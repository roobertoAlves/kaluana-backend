-- Novo papel: profissional de saúde.
ALTER TABLE users DROP CONSTRAINT ck_users_role;
ALTER TABLE users ADD CONSTRAINT ck_users_role CHECK (role IN ('PRIMARY', 'RESPONSIBLE', 'PROFESSIONAL'));

-- O número do conselho fica salvo, sem validação automática.
CREATE TABLE professional_profiles (
    user_id UUID PRIMARY KEY REFERENCES users (id) ON DELETE RESTRICT,
    profession VARCHAR(12) NOT NULL,
    council_number VARCHAR(20) NOT NULL,
    council_uf CHAR(2) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_professional_profession CHECK (profession IN ('PSICOLOGO', 'PSIQUIATRA', 'OUTRO')),
    CONSTRAINT ck_professional_uf CHECK (council_uf ~ '^[A-Z]{2}$')
);

-- Menor de 12 anos só compartilha dados depois do consentimento de um responsável legal vinculado.
CREATE TABLE guardian_consents (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    minor_id UUID NOT NULL REFERENCES users (id) ON DELETE RESTRICT,
    guardian_id UUID NOT NULL REFERENCES users (id) ON DELETE RESTRICT,
    given_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    revoked_at TIMESTAMPTZ
);
CREATE UNIQUE INDEX uk_guardian_consents_active ON guardian_consents (minor_id, guardian_id) WHERE revoked_at IS NULL;

-- Novos tipos de acesso registrados para o titular dos dados.
ALTER TABLE access_logs ALTER COLUMN action TYPE VARCHAR(20);
ALTER TABLE access_logs DROP CONSTRAINT ck_access_logs_action;
ALTER TABLE access_logs ADD CONSTRAINT ck_access_logs_action CHECK (action IN
    ('VIEW_REPORT', 'EXPORT_PDF', 'VIEW_PATIENTS', 'VIEW_SUMMARY', 'VIEW_DEPENDENTS', 'VIEW_APPOINTMENTS'));
