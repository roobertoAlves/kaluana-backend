-- A consulta é o eixo do app: o que levar, o que anotar e o que ficou combinado.
CREATE TABLE appointments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users (id) ON DELETE RESTRICT,
    title VARCHAR(120) NOT NULL,
    professional_name VARCHAR(120),
    location VARCHAR(160),
    scheduled_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    deleted_at TIMESTAMPTZ
);
CREATE INDEX idx_appointments_user_scheduled ON appointments (user_id, scheduled_at DESC);

CREATE TABLE appointment_items (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    appointment_id UUID NOT NULL REFERENCES appointments (id) ON DELETE RESTRICT,
    text VARCHAR(200) NOT NULL,
    origin VARCHAR(4) NOT NULL DEFAULT 'USER',
    done BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    deleted_at TIMESTAMPTZ,
    CONSTRAINT ck_appointment_items_origin CHECK (origin IN ('USER', 'AI'))
);
CREATE INDEX idx_appointment_items_appointment ON appointment_items (appointment_id, created_at);

-- Combinado da consulta que virou tarefa.
ALTER TABLE tasks ADD COLUMN origin_appointment_id UUID REFERENCES appointments (id) ON DELETE RESTRICT;
CREATE INDEX idx_tasks_origin_appointment ON tasks (origin_appointment_id) WHERE origin_appointment_id IS NOT NULL;

-- Permissão nova do vínculo: ver as consultas (desligada por padrão).
ALTER TABLE responsible_links ADD COLUMN share_appointments BOOLEAN NOT NULL DEFAULT FALSE;
