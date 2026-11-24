-- Aplicacion manual tras respaldo y prueba aislada. Hibernate permanece en validate.
-- psql -X -v ON_ERROR_STOP=1 -d polleria_integral -f scripts/etapa-3.5-cobro-salon.sql
-- No modifica pagos anteriores ni datos de otros canales.
BEGIN;
SET LOCAL lock_timeout = '10s';
LOCK TABLE pagos IN SHARE ROW EXCLUSIVE MODE;
ALTER TABLE pagos ADD COLUMN IF NOT EXISTS operacion_id UUID;
ALTER TABLE pagos ADD COLUMN IF NOT EXISTS huella_solicitud VARCHAR(64);
DO $$ BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid='pagos'::regclass AND conname='chk_pago_operacion_huella') THEN
        ALTER TABLE pagos ADD CONSTRAINT chk_pago_operacion_huella CHECK (
            (operacion_id IS NULL AND huella_solicitud IS NULL)
            OR (operacion_id IS NOT NULL AND huella_solicitud IS NOT NULL AND huella_solicitud ~ '^[a-f0-9]{64}$')
        );
    END IF;
END $$;
CREATE UNIQUE INDEX IF NOT EXISTS uk_pagos_operacion_pedido ON pagos(operacion_id,pedido_id);
CREATE INDEX IF NOT EXISTS idx_pagos_metodo_referencia ON pagos(metodo_pago,upper(btrim(referencia_transaccion)));
COMMIT;
