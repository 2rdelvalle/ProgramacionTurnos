CREATE TABLE actualizacion_area (
 id bigserial PRIMARY KEY, area_id bigint NOT NULL REFERENCES area(id),
 fecha timestamp NOT NULL DEFAULT localtimestamp, titulo varchar(160) NOT NULL,
 mensaje varchar(500) NOT NULL, dia date NOT NULL DEFAULT current_date
);
CREATE INDEX ix_actualizacion_area_fecha ON actualizacion_area(area_id,id DESC);
CREATE TABLE actualizacion_leida (
 usuario_id bigint NOT NULL REFERENCES usuario(id), actualizacion_id bigint NOT NULL REFERENCES actualizacion_area(id) ON DELETE CASCADE,
 PRIMARY KEY(usuario_id,actualizacion_id)
);
CREATE FUNCTION avisar_actualizacion_area() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE area_destino bigint; persona text; titulo_aviso text; dia_aviso date;
BEGIN
 IF TG_TABLE_NAME='programacion_extendido' THEN
   IF NEW.estado IS NOT DISTINCT FROM OLD.estado OR NEW.estado NOT IN ('APROBADA','AJUSTADA','CERRADA') THEN RETURN NEW; END IF;
   area_destino:=NEW.area_id; dia_aviso:=coalesce(NEW.inicio_ajustado,NEW.inicio_programado)::date;
   titulo_aviso:=CASE WHEN NEW.estado='CERRADA' THEN 'Turno cerrado' ELSE 'Programación aprobada' END;
 ELSIF TG_TABLE_NAME='lista_alimentacion_persona' THEN
   area_destino:=NEW.area_id;
   SELECT fecha INTO dia_aviso FROM lista_alimentacion WHERE id=NEW.lista_id;
   titulo_aviso:='Alimentación asignada';
 ELSE
   SELECT coalesce(p.area_id,c.area_id) INTO area_destino FROM colaborador c LEFT JOIN programacion_extendido p ON p.id=NEW.programacion_id WHERE c.id=NEW.colaborador_id;
   SELECT salida::date INTO dia_aviso FROM viaje_transporte WHERE id=NEW.viaje_id;
   titulo_aviso:='Transporte asignado';
 END IF;
 SELECT nombres || ' ' || apellidos INTO persona FROM colaborador WHERE id=NEW.colaborador_id;
 INSERT INTO actualizacion_area(area_id,titulo,mensaje,dia) VALUES(area_destino,titulo_aviso,titulo_aviso || ': ' || persona,coalesce(dia_aviso,current_date));
 RETURN NEW;
END $$;
CREATE TRIGGER avisar_estado_area AFTER UPDATE OF estado ON programacion_extendido FOR EACH ROW EXECUTE FUNCTION avisar_actualizacion_area();
CREATE TRIGGER avisar_comida_area AFTER INSERT ON lista_alimentacion_persona FOR EACH ROW EXECUTE FUNCTION avisar_actualizacion_area();
CREATE TRIGGER avisar_transporte_area AFTER INSERT ON viaje_pasajero FOR EACH ROW EXECUTE FUNCTION avisar_actualizacion_area();
