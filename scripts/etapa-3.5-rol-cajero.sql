-- Ejecutar manualmente con la aplicacion detenida y un respaldo previo.
-- psql -X -v ON_ERROR_STOP=1 -d polleria_integral -f scripts/etapa-3.5-rol-cajero.sql
-- Reejecutable. Solo amplia la restriccion de roles y agrega CAJERO si no existe.
-- No crea usuarios, no reasigna roles, no modifica pedidos, stock ni pagos.
BEGIN;
SET LOCAL lock_timeout = '10s';
LOCK TABLE roles IN SHARE ROW EXCLUSIVE MODE;
DO $$
DECLARE restriccion RECORD;
BEGIN
    IF EXISTS (SELECT 1 FROM roles WHERE nombre NOT IN ('ADMIN','MOZO','COCINERO','REPARTIDOR','CLIENTE','CAJERO')) THEN
        RAISE EXCEPTION 'Hay roles no reconocidos: revisar sin modificar datos.';
    END IF;
    FOR restriccion IN
        SELECT conname FROM pg_constraint
        WHERE conrelid='roles'::regclass AND contype='c'
          AND (SELECT attnum FROM pg_attribute WHERE attrelid='roles'::regclass AND attname='nombre') = ANY(conkey)
    LOOP
        IF restriccion.conname NOT IN ('roles_nombre_check','chk_roles_nombre','chk_roles_nombre_cajero') THEN
            RAISE EXCEPTION 'Restriccion de roles desconocida: %. Revisar antes de migrar.',restriccion.conname;
        END IF;
        EXECUTE format('ALTER TABLE roles DROP CONSTRAINT %I',restriccion.conname);
    END LOOP;
END $$;
ALTER TABLE roles ADD CONSTRAINT chk_roles_nombre_cajero
    CHECK (nombre IN ('ADMIN','MOZO','COCINERO','REPARTIDOR','CLIENTE','CAJERO'));
INSERT INTO roles(nombre,descripcion)
SELECT 'CAJERO','Cajero de salon: consulta de atenciones y cuenta acumulada'
WHERE NOT EXISTS (SELECT 1 FROM roles WHERE nombre='CAJERO');
COMMIT;
