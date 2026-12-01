ALTER TABLE colaborador ADD COLUMN fecha_retiro date;
ALTER TABLE colaborador ADD COLUMN motivo_retiro varchar(500);
ALTER TABLE colaborador ADD CONSTRAINT ck_colaborador_retirado_inactivo CHECK(fecha_retiro IS NULL OR activo=false);
INSERT INTO novedad(nombre,activa) VALUES('LICENCIA DE MATERNIDAD',true) ON CONFLICT(nombre) DO NOTHING;
