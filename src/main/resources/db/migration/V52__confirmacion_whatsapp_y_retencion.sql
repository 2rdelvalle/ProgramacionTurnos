ALTER TABLE notificacion_sms ADD COLUMN proxima_consulta timestamp;
-- Los acuses históricos se verifican por ID, sin volver a enviar los mensajes.
UPDATE notificacion_sms SET estado='PENDIENTE', enviado_at=NULL,
    ultimo_error='Pendiente de confirmación de WhatsApp.'
WHERE envio_whatsapp AND estado='ENVIADO' AND nullif(trim(id_mensaje_proveedor),'') IS NOT NULL
    AND id_mensaje_proveedor NOT LIKE 'FAKE-%';
UPDATE notificacion_sms SET estado='CANCELADO', enviado_at=NULL, ultimo_error='Sin constancia de envío por WhatsApp.'
WHERE (NOT envio_android AND NOT envio_whatsapp AND estado IN ('ENVIADO','PENDIENTE','FALLIDO'))
   OR (envio_whatsapp AND estado='ENVIADO');
CREATE INDEX notificacion_whatsapp_pendiente ON notificacion_sms(proxima_consulta, id)
    WHERE envio_whatsapp AND estado IN ('PENDIENTE','FALLIDO');
ALTER TABLE seguridad_intento ADD COLUMN ultima_actividad timestamptz NOT NULL DEFAULT now();
CREATE INDEX seguridad_intento_actividad ON seguridad_intento(ultima_actividad);
CREATE INDEX seguridad_acceso_fecha ON seguridad_acceso(fecha);
