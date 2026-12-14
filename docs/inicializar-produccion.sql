-- Ejecutar con psql desde el directorio privado que contiene colaboradores.csv.
-- Solo para la inicialización de una BD NUEVA ya migrada por Flyway, con la aplicación detenida.
-- Encabezado CSV UTF-8: documento,nombres,apellidos,area,cargo,celular
-- Usar el nombre de BD mardique_produccion_nueva. Mantener el respaldo de la BD anterior.
\set ON_ERROR_STOP on
BEGIN;
DO $$ BEGIN
 IF current_database() <> 'mardique_produccion_nueva' OR to_regclass('public.inicializacion_produccion') IS NOT NULL THEN
   RAISE EXCEPTION 'Se requiere la base nueva dedicada, sin inicialización anterior';
 END IF;
 IF NOT EXISTS (SELECT FROM flyway_schema_history WHERE version='52' AND success) THEN
   RAISE EXCEPTION 'Complete las migraciones Flyway antes de cargar la planta';
 END IF;
END $$;
CREATE TEMP TABLE planta (
 documento varchar(30) PRIMARY KEY CHECK (trim(documento) <> ''),
 nombres varchar(120) NOT NULL CHECK (trim(nombres) <> ''),
 apellidos varchar(120) NOT NULL CHECK (trim(apellidos) <> ''),
 area varchar(120) NOT NULL CHECK (trim(area) <> ''),
 cargo varchar(120) NOT NULL CHECK (trim(cargo) <> ''),
 celular varchar(10) CHECK (celular ~ '^3[0-9]{9}$')
) ON COMMIT DROP;
\copy planta FROM 'colaboradores.csv' WITH (FORMAT csv, HEADER true, ENCODING 'UTF8')
DO $$ BEGIN
 IF NOT EXISTS (SELECT FROM planta) THEN RAISE EXCEPTION 'La planta está vacía'; END IF;
END $$;
\prompt 'Hash BCrypt del administrador sistemas: ' hash_admin
CREATE TEMP TABLE clave (hash text NOT NULL CHECK (hash ~ '^\$2[aby]\$(1[0-9]|2[0-9]|3[01])\$[./A-Za-z0-9]{53}$')) ON COMMIT DROP;
INSERT INTO clave VALUES (:'hash_admin');
CREATE TEMP TABLE codigos_area ON COMMIT DROP AS SELECT lower(trim(nombre)) AS nombre,codigo FROM area;
TRUNCATE area,cargo,colaborador,usuario,programacion_extendido,vehiculo,destino,viaje_transporte,
 lista_alimentacion,notificacion_sms,corte_nomina,auditoria,seguridad_acceso,seguridad_intento,
 incidencia_operativa,actualizacion_area,resumen_recepcion,maquinaria,habilitacion,tipo_operacion RESTART IDENTITY CASCADE;
INSERT INTO area(codigo,nombre) SELECT coalesce(c.codigo,'P-'||row_number() OVER (ORDER BY a.area)),a.area FROM (SELECT DISTINCT area FROM planta) a LEFT JOIN codigos_area c ON c.nombre=lower(trim(a.area));
INSERT INTO cargo(nombre) SELECT DISTINCT cargo FROM planta;
INSERT INTO cargo_area(cargo_id,area_id) SELECT DISTINCT c.id,a.id FROM planta p JOIN cargo c ON c.nombre=p.cargo JOIN area a ON a.nombre=p.area;
INSERT INTO colaborador(documento,nombres,apellidos,area_id,cargo_id,celular)
 SELECT p.documento,p.nombres,p.apellidos,a.id,c.id,p.celular FROM planta p JOIN cargo c ON c.nombre=p.cargo JOIN area a ON a.nombre=p.area;
WITH nuevo AS (INSERT INTO usuario(username,nombre_completo,password_hash) SELECT 'sistemas','Sistemas',hash FROM clave RETURNING id)
 INSERT INTO usuario_rol(usuario_id,rol) SELECT id,'ADMIN' FROM nuevo;
CREATE TABLE inicializacion_produccion AS SELECT now() AS fecha,count(*) AS colaboradores FROM planta;
COMMIT;

