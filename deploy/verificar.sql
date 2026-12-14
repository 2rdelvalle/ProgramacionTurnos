\set ON_ERROR_STOP on
SELECT username, activo FROM usuario;
SELECT rol FROM usuario_rol;
SELECT 'colaboradores' AS dato,count(*) FROM colaborador
UNION ALL SELECT 'programaciones',count(*) FROM programacion_extendido
UNION ALL SELECT 'horas ejecutadas',count(*) FROM hora_extra_ejecutada
UNION ALL SELECT 'viajes',count(*) FROM viaje_transporte
UNION ALL SELECT 'listas de alimentos',count(*) FROM lista_alimentacion
UNION ALL SELECT 'notificaciones',count(*) FROM notificacion_sms;
SELECT rolname,rolsuper,rolcreatedb,rolcreaterole,rolreplication FROM pg_roles WHERE rolname='programacion_app';
SELECT has_schema_privilege('programacion_app','public','CREATE') AS puede_crear_tablas,
       has_table_privilege('programacion_app','usuario','TRUNCATE') AS puede_truncar,
       has_table_privilege('programacion_app','flyway_schema_history','UPDATE') AS puede_modificar_migraciones;
SELECT version, success FROM flyway_schema_history ORDER BY installed_rank DESC LIMIT 1;
