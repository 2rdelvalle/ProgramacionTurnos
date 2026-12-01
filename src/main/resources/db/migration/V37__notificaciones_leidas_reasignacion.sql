ALTER TABLE actualizacion_leida ADD COLUMN leida_at timestamp NOT NULL DEFAULT LOCALTIMESTAMP;
CREATE INDEX ix_actualizacion_leida_fecha ON actualizacion_leida(usuario_id,leida_at);
CREATE TABLE alimentacion_reasignable (
 programacion_id bigint NOT NULL REFERENCES programacion_extendido(id) ON DELETE CASCADE,
 fecha date NOT NULL, tipo varchar(20) NOT NULL,
 PRIMARY KEY(programacion_id,fecha)
);
