-- El aviso para Talento Humano se almacena en la misma cola de WhatsApp,
-- sin asociarlo a un colaborador destinatario.
ALTER TABLE notificacion_sms
    DROP CONSTRAINT IF EXISTS notificacion_sms_tipo_check;

ALTER TABLE notificacion_sms
    ADD CONSTRAINT notificacion_sms_tipo_check
    CHECK (tipo IN ('CONFIRMACION', 'ACTUALIZACION', 'CANCELACION', 'ASIGNACION', 'AVISO_TALENTO_HUMANO'));
