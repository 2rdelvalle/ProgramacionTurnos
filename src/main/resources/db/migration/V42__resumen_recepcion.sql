ALTER TABLE viaje_transporte ADD COLUMN responsable_recepcion_id bigint REFERENCES colaborador(id);
ALTER TABLE actualizacion_area ADD COLUMN emisor_id bigint REFERENCES usuario(id);
CREATE TABLE resumen_recepcion (
 id bigserial PRIMARY KEY, dia date NOT NULL, tipo varchar(30) NOT NULL,
 referencia_id bigint NOT NULL, descripcion varchar(160) NOT NULL,
 responsable varchar(250) NOT NULL, resultado varchar(30) NOT NULL,
 motivo varchar(500) NOT NULL, recibido_en timestamp NOT NULL DEFAULT localtimestamp,
 registrado_por varchar(60) NOT NULL,
 UNIQUE(tipo,referencia_id)
);
ALTER TABLE notificacion_sms DROP CONSTRAINT notificacion_sms_estado_check;
ALTER TABLE notificacion_sms ADD CONSTRAINT notificacion_sms_estado_check CHECK(estado IN ('PENDIENTE','ENVIADO','FALLIDO','CANCELADO'));
