CREATE TABLE configuracion_alimentacion (
 id smallint PRIMARY KEY CHECK(id=1), merienda time NOT NULL, cena time NOT NULL,
 actualizado_por varchar(60), motivo varchar(500), actualizado_en timestamp NOT NULL DEFAULT localtimestamp
);
INSERT INTO configuracion_alimentacion(id,merienda,cena) VALUES(1,'19:00','15:40');

ALTER TABLE vehiculo ADD COLUMN marca_modelo varchar(100);
