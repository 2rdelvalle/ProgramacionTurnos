CREATE OR REPLACE FUNCTION avisar_envio_bloque() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
 IF NEW.estado='ENVIADA' AND OLD.estado IS DISTINCT FROM NEW.estado THEN
  IF NOT EXISTS(SELECT 1 FROM programacion_extendido p WHERE p.bloque_id=NEW.bloque_id AND p.id<>NEW.id AND p.estado='ENVIADA') THEN
   INSERT INTO actualizacion_area(area_id,titulo,mensaje,dia,emisor_id)
   VALUES(NEW.area_id,'Propuesta enviada','Se envió un bloque de ' || lower(NEW.tipo) || ' para revisión de Talento Humano.',NEW.inicio_programado::date,NEW.solicitante_id);
  END IF;
 END IF;
 RETURN NEW;
END $$;
