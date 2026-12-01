ALTER TABLE notificacion_sms ALTER COLUMN mensaje TYPE text, ADD COLUMN partes_aceptadas integer NOT NULL DEFAULT 0;
