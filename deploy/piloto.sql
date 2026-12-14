-- Ejecutado dentro de una transaccion por CargarPiloto.java.
DO $$ BEGIN
 IF to_regclass('public.carga_piloto') IS NOT NULL THEN RAISE EXCEPTION 'El piloto ya fue cargado'; END IF;
 IF EXISTS(SELECT FROM colaborador) OR EXISTS(SELECT FROM programacion_extendido) THEN
  RAISE EXCEPTION 'La base ya tiene personal o programaciones; se requiere conciliar sin sobrescribir';
 END IF;
 IF EXISTS(SELECT FROM usuario WHERE username <> 'sistemas') THEN RAISE EXCEPTION 'Existen otras cuentas: revisar antes de cargar'; END IF;
END $$;
CREATE FUNCTION pg_temp.normalizar(text) RETURNS text LANGUAGE sql IMMUTABLE AS $$
 SELECT regexp_replace(regexp_replace(translate(upper($1),'ÁÉÍÓÚÜÑ','AEIOUUN'), '\m(DE|DEL|EN|LA|EL|LOS|LAS)\M', '', 'g'), '[^A-Z0-9]', '', 'g')
$$;
CREATE TEMP TABLE planta AS SELECT p.* FROM entrada,
 jsonb_to_recordset(datos->'personal') AS p(codigo text,nombres text,apellidos text,area text,area_nombre text,cargo text,celular text,fuente text);
CREATE TEMP TABLE actividades AS SELECT a.* FROM entrada,
 jsonb_to_recordset(datos->'actividades') AS a(codigo text,nombre text);
CREATE TEMP TABLE equipos AS SELECT e.* FROM entrada,
 jsonb_to_recordset(datos->'equipos') AS e(identificador text,tipo text);
CREATE TEMP TABLE cuentas AS SELECT u.* FROM entrada,
 jsonb_to_recordset(datos->'cuentas') AS u(username text,nombre text,area text,roles text[]);
DO $$ BEGIN
 IF (SELECT count(*) FROM planta) <> 103 OR (SELECT count(*) FROM cuentas) <> 11 THEN RAISE EXCEPTION 'Cantidad de datos inesperada'; END IF;
 IF EXISTS(SELECT FROM planta WHERE nombres IS NULL OR apellidos IS NULL OR area IS NULL OR cargo IS NULL) THEN RAISE EXCEPTION 'Faltan datos'; END IF;
 IF EXISTS(SELECT FROM planta WHERE celular IS NOT NULL AND celular !~ '^3[0-9]{9}$') THEN RAISE EXCEPTION 'Telefono invalido'; END IF;
 IF EXISTS(SELECT nombres,apellidos FROM planta GROUP BY nombres,apellidos HAVING count(*)>1) THEN RAISE EXCEPTION 'Persona repetida'; END IF;
 IF EXISTS(SELECT pg_temp.normalizar(nombre) FROM actividades GROUP BY 1 HAVING count(*)>1) THEN RAISE EXCEPTION 'Actividad repetida'; END IF;
 IF EXISTS(SELECT FROM planta WHERE upper(cargo) LIKE '%GERENTE%' OR upper(area_nombre) LIKE '%JURID%' OR upper(nombres||' '||apellidos) LIKE '%LAURA%GARCIA%') THEN RAISE EXCEPTION 'Persona excluida en la carga'; END IF;
END $$;
INSERT INTO area(codigo,nombre,activa) SELECT DISTINCT area,area_nombre,true FROM planta
 ON CONFLICT(codigo) DO UPDATE SET nombre=EXCLUDED.nombre,activa=true;
UPDATE area SET activa=false WHERE codigo NOT IN (SELECT area FROM planta);
INSERT INTO cargo(nombre,activo)
 SELECT DISTINCT ON(pg_temp.normalizar(p.cargo)) p.cargo,true FROM planta p
 WHERE NOT EXISTS(SELECT FROM cargo c WHERE pg_temp.normalizar(c.nombre)=pg_temp.normalizar(p.cargo));
CREATE TEMP TABLE cargos_elegidos AS SELECT p.codigo,min(c.id) AS cargo_id FROM planta p JOIN cargo c ON pg_temp.normalizar(c.nombre)=pg_temp.normalizar(p.cargo) GROUP BY p.codigo;
UPDATE cargo SET activo=true WHERE id IN(SELECT cargo_id FROM cargos_elegidos);
INSERT INTO cargo_area(cargo_id,area_id) SELECT DISTINCT c.cargo_id,a.id FROM planta p JOIN cargos_elegidos c USING(codigo) JOIN area a ON a.codigo=p.area ON CONFLICT DO NOTHING;
INSERT INTO colaborador(documento,nombres,apellidos,area_id,cargo_id,celular,turno_id,comentario)
 SELECT NULL,p.nombres,p.apellidos,a.id,c.cargo_id,p.celular,NULL,'Piloto autorizado: documento pendiente de registrar.' FROM planta p JOIN cargos_elegidos c USING(codigo) JOIN area a ON a.codigo=p.area;
CREATE TABLE carga_piloto_persona(codigo text PRIMARY KEY,colaborador_id bigint NOT NULL UNIQUE REFERENCES colaborador(id),fuente text NOT NULL);
INSERT INTO carga_piloto_persona SELECT p.codigo,c.id,p.fuente FROM planta p JOIN colaborador c USING(nombres,apellidos);
-- Normalizar el nombre de actividades existentes; conservar sus IDs y requisitos.
UPDATE tipo_operacion t SET nombre=a.nombre,activo=true FROM actividades a WHERE pg_temp.normalizar(t.nombre)=pg_temp.normalizar(a.nombre);
INSERT INTO tipo_operacion(codigo,nombre,activo) SELECT a.codigo,a.nombre,true FROM actividades a WHERE NOT EXISTS(SELECT FROM tipo_operacion t WHERE pg_temp.normalizar(t.nombre)=pg_temp.normalizar(a.nombre));
INSERT INTO maquinaria(identificador,tipo,activa) SELECT identificador,tipo,true FROM equipos ON CONFLICT(identificador) DO UPDATE SET tipo=EXCLUDED.tipo,activa=true;
-- Las volquetas quedan como equipo operativo: no se inventan cupos ni conductor de transporte de personal.
INSERT INTO usuario(username,nombre_completo,password_hash,activo) SELECT username,nombre,(SELECT hash FROM clave),true FROM cuentas
 ON CONFLICT(username) DO UPDATE SET nombre_completo=EXCLUDED.nombre_completo,password_hash=EXCLUDED.password_hash,activo=true,version_sesion=usuario.version_sesion+1;
DELETE FROM usuario_rol WHERE usuario_id IN (SELECT u.id FROM usuario u JOIN cuentas c USING(username));
DELETE FROM usuario_area WHERE usuario_id IN (SELECT u.id FROM usuario u JOIN cuentas c USING(username));
INSERT INTO usuario_rol SELECT u.id,unnest(c.roles) FROM usuario u JOIN cuentas c USING(username);
INSERT INTO usuario_area SELECT u.id,a.id FROM cuentas c JOIN usuario u USING(username) JOIN area a ON a.codigo=c.area;
CREATE TABLE carga_piloto(fecha timestamptz NOT NULL DEFAULT now(),colaboradores int NOT NULL,cuentas int NOT NULL,origen text NOT NULL);
INSERT INTO carga_piloto(colaboradores,cuentas,origen) VALUES(103,11,'Excel corporativo y lista autorizada del 14/12/2026; sin documentos ni horarios.');
DO $$ BEGIN
 IF (SELECT count(*) FROM colaborador WHERE documento IS NULL AND turno_id IS NULL) <> 103 THEN RAISE EXCEPTION 'Verificacion de personal fallida'; END IF;
 IF (SELECT count(*) FROM usuario) <> 11 THEN RAISE EXCEPTION 'Verificacion de cuentas fallida'; END IF;
 IF EXISTS(SELECT pg_temp.normalizar(nombre) FROM tipo_operacion WHERE activo GROUP BY 1 HAVING count(*)>1) THEN RAISE EXCEPTION 'Quedaron actividades duplicadas'; END IF;
END $$;
