-- Cada aviso describe la acción y no repite el título como contenido.
CREATE OR REPLACE FUNCTION avisar_actualizacion_area() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE area_destino bigint; persona text; titulo_aviso text; dia_aviso date;
 detalle text; inicio timestamp; fin timestamp; comida text; trayecto text;
BEGIN
 SELECT nombres || ' ' || apellidos INTO persona FROM colaborador WHERE id=NEW.colaborador_id;
 IF TG_TABLE_NAME='programacion_extendido' THEN
   IF NEW.estado NOT IN ('APROBADA','AJUSTADA','CERRADA','RECHAZADA') THEN RETURN NEW; END IF;
   IF NEW.estado IS NOT DISTINCT FROM OLD.estado AND
      (NEW.estado <> 'AJUSTADA' OR
       (NEW.inicio_ajustado IS NOT DISTINCT FROM OLD.inicio_ajustado AND NEW.fin_ajustado IS NOT DISTINCT FROM OLD.fin_ajustado)) THEN RETURN NEW; END IF;
   area_destino:=NEW.area_id;
   inicio:=coalesce(NEW.inicio_ajustado,NEW.inicio_programado);
   fin:=coalesce(NEW.fin_ajustado,NEW.fin_programado);
   dia_aviso:=inicio::date;
   titulo_aviso:=CASE NEW.estado WHEN 'AJUSTADA' THEN 'Programación corregida' WHEN 'CERRADA' THEN 'Turno cerrado' WHEN 'RECHAZADA' THEN 'Propuesta rechazada' ELSE 'Programación aprobada' END;
   detalle:=CASE NEW.estado
     WHEN 'AJUSTADA' THEN 'Se corrigió el horario de ' || persona || '. Nuevo horario: '
     WHEN 'CERRADA' THEN 'Se cerró el turno de ' || persona || '. Horario: '
     WHEN 'RECHAZADA' THEN 'No se aprobó la propuesta de ' || persona || '. Horario solicitado: '
     ELSE 'Se autorizó el turno de ' || persona || '. Horario: ' END
     || to_char(inicio,'DD/MM/YYYY HH12:MI AM') || ' a ' || to_char(fin,'DD/MM/YYYY HH12:MI AM') || '.';
 ELSIF TG_TABLE_NAME='lista_alimentacion_persona' THEN
   area_destino:=NEW.area_id;
   SELECT fecha,tipo INTO dia_aviso,comida FROM lista_alimentacion WHERE id=NEW.lista_id;
   titulo_aviso:=CASE comida WHEN 'CENA' THEN 'Cena asignada' ELSE 'Merienda asignada' END;
   detalle:=persona || ' fue incluido en la lista de ' || lower(comida) || ' del ' || to_char(dia_aviso,'DD/MM/YYYY') || '.';
 ELSE
   SELECT coalesce(p.area_id,c.area_id) INTO area_destino FROM colaborador c LEFT JOIN programacion_extendido p ON p.id=NEW.programacion_id WHERE c.id=NEW.colaborador_id;
   SELECT salida,tipo INTO inicio,trayecto FROM viaje_transporte WHERE id=NEW.viaje_id;
   dia_aviso:=inicio::date;
   titulo_aviso:=CASE trayecto WHEN 'INGRESO' THEN 'Transporte de ingreso asignado' ELSE 'Transporte de salida asignado' END;
   detalle:=persona || ' tiene vehículo asignado para ' || lower(trayecto) || ' el ' || to_char(inicio,'DD/MM/YYYY HH12:MI AM') || '.';
 END IF;
 INSERT INTO actualizacion_area(area_id,titulo,mensaje,dia) VALUES(area_destino,titulo_aviso,left(detalle,500),coalesce(dia_aviso,current_date));
 RETURN NEW;
END $$;

-- Un segundo ajuste también debe avisarse aunque el estado siga siendo AJUSTADA.
DROP TRIGGER avisar_estado_area ON programacion_extendido;
CREATE TRIGGER avisar_estado_area AFTER UPDATE OF estado,inicio_ajustado,fin_ajustado ON programacion_extendido FOR EACH ROW EXECUTE FUNCTION avisar_actualizacion_area();
