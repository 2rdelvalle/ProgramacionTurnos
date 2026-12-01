-- Se mantienen los turnos históricos para no romper las asignaciones existentes.
UPDATE turno SET activo = (codigo IN ('TDIA','TNOCHE'));
UPDATE turno SET nombre = CASE codigo WHEN 'TDIA' THEN 'Turno día' ELSE 'Turno noche' END WHERE codigo IN ('TDIA','TNOCHE');
CREATE FUNCTION avisar_envio_bloque() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
 IF NEW.estado='ENVIADA' AND OLD.estado IS DISTINCT FROM NEW.estado THEN
  IF NOT EXISTS(SELECT 1 FROM programacion_extendido p WHERE p.bloque_id=NEW.bloque_id AND p.id<>NEW.id AND p.estado='ENVIADA') THEN
   INSERT INTO actualizacion_area(area_id,titulo,mensaje,dia)
   VALUES(NEW.area_id,'Propuesta enviada','Se envió un bloque de ' || lower(NEW.tipo) || ' para revisión de Talento Humano.',NEW.inicio_programado::date);
  END IF;
 END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER avisar_envio_bloque AFTER UPDATE OF estado ON programacion_extendido FOR EACH ROW EXECUTE FUNCTION avisar_envio_bloque();
