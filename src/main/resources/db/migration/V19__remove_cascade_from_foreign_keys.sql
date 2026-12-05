-- Recria toda chave estrangeira que apaga em cascata (confdeltype = 'c') com ON DELETE RESTRICT.
-- A remoção de dados passa a ser lógica (deleted_at) e as filhas são apagadas de forma explícita.
-- As migrações antigas não são editadas: o Flyway rejeita checksum alterado.
DO $$
DECLARE
    fk RECORD;
BEGIN
    FOR fk IN
        SELECT c.conrelid::regclass AS table_name,
               c.conname AS constraint_name,
               regexp_replace(pg_get_constraintdef(c.oid), 'ON DELETE [A-Z ]+$', 'ON DELETE RESTRICT') AS definition
        FROM pg_constraint c
        JOIN pg_namespace n ON n.oid = c.connamespace
        WHERE c.contype = 'f'
          AND c.confdeltype = 'c'
          AND n.nspname = current_schema()
    LOOP
        EXECUTE format('ALTER TABLE %s DROP CONSTRAINT %I', fk.table_name, fk.constraint_name);
        EXECUTE format('ALTER TABLE %s ADD CONSTRAINT %I %s', fk.table_name, fk.constraint_name, fk.definition);
    END LOOP;
END
$$;
