ALTER TABLE programacion_extendido ADD COLUMN bloque_id varchar(36);
-- Los registros antiguos se conservan como bloques individuales: no se infieren envíos.
UPDATE programacion_extendido SET bloque_id = md5('historico-' || id::text)::uuid::text;
ALTER TABLE programacion_extendido ALTER COLUMN bloque_id SET DEFAULT gen_random_uuid()::text;
ALTER TABLE programacion_extendido ALTER COLUMN bloque_id SET NOT NULL;
CREATE INDEX ix_programacion_bloque ON programacion_extendido(bloque_id);
ALTER TABLE viaje_transporte ALTER COLUMN destino_id DROP NOT NULL;
