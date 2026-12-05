-- Consentimento específico para a IA (dados vão para servidores nos EUA: LGPD art. 33). Desligada por padrão.
CREATE TABLE ai_consents (
    user_id UUID PRIMARY KEY REFERENCES users (id) ON DELETE RESTRICT,
    version VARCHAR(10) NOT NULL,
    consented_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    revoked_at TIMESTAMPTZ
);

-- Sugestões do agente: aparecem ao abrir o app e ficam registradas (também servem de dado para o relatório do TCC).
CREATE TABLE ai_suggestions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users (id) ON DELETE RESTRICT,
    type VARCHAR(20) NOT NULL,
    ref_id UUID NOT NULL,
    message VARCHAR(200) NOT NULL,
    dedupe_key VARCHAR(80) NOT NULL,
    status VARCHAR(9) NOT NULL DEFAULT 'PENDING',
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    resolved_at TIMESTAMPTZ,
    CONSTRAINT ck_ai_suggestions_type CHECK (type IN ('AGENDA_REVIEW', 'BRING_ITEMS', 'BREAK_TASK')),
    CONSTRAINT ck_ai_suggestions_status CHECK (status IN ('PENDING', 'ACCEPTED', 'DISMISSED'))
);
CREATE INDEX idx_ai_suggestions_user_status ON ai_suggestions (user_id, status);
CREATE INDEX idx_ai_suggestions_user_key ON ai_suggestions (user_id, dedupe_key, created_at DESC);

-- Quantas vezes a tarefa foi empurrada para o dia seguinte (gatilho de "quebrar em etapas?").
ALTER TABLE tasks ADD COLUMN postponed_count SMALLINT NOT NULL DEFAULT 0;

-- Pauta da consulta, editada e compartilhada pela pessoa.
ALTER TABLE appointments ADD COLUMN agenda_text VARCHAR(2000);
