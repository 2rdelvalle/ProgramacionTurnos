-- El destinatario de avisos de coordinación es un contacto de TH configurable,
-- no necesariamente una ficha de colaborador con cuenta de usuario.
CREATE TABLE configuracion_notificacion_th (
    id SMALLINT PRIMARY KEY CHECK (id = 1),
    celular VARCHAR(20),
    actualizado_por VARCHAR(60),
    motivo VARCHAR(500),
    actualizado_en TIMESTAMP NOT NULL DEFAULT localtimestamp,
    CONSTRAINT ck_configuracion_notificacion_th_celular
        CHECK (celular IS NULL OR celular ~ '^3[0-9]{9}$')
);

INSERT INTO configuracion_notificacion_th (id, celular, motivo)
VALUES (1, NULL, 'Configuración inicial del destinatario de novedades de Talento Humano.');

-- Avisos internos a TH se relacionan con la programación, pero no con el
-- colaborador que recibió el cambio de turno.
ALTER TABLE notificacion_sms ALTER COLUMN colaborador_id DROP NOT NULL;

ALTER TABLE notificacion_sms
    DROP CONSTRAINT notificacion_sms_tipo_check;
ALTER TABLE notificacion_sms
    ADD CONSTRAINT notificacion_sms_tipo_check
    CHECK (tipo IN ('CONFIRMACION', 'ACTUALIZACION', 'CANCELACION', 'ASIGNACION', 'AVISO_TALENTO_HUMANO'));
