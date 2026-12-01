ALTER TABLE area ADD COLUMN foto_png bytea;
ALTER TABLE usuario ADD COLUMN eliminado boolean NOT NULL DEFAULT false;
UPDATE usuario SET activo=false, eliminado=true, version_sesion=version_sesion+1 WHERE lower(username)='nomina';
