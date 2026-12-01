-- ---------------------------------------------------------------------
-- Normaliza las cuentas entregadas para el acceso al aplicativo.
--
-- V27 solo insertaba las cuentas nuevas y usaba ON CONFLICT DO NOTHING.
-- Por eso una base que ya tenia usuarios podia conservar una clave
-- diferente, y una base nueva podia quedar sin las cuentas de arranque.
-- Todas estas cuentas usan la clave inicial "basico"; debe cambiarse
-- despues del primer acceso en ambientes productivos.
-- ---------------------------------------------------------------------

INSERT INTO usuario (username, password_hash, nombre_completo, activo)
VALUES
    ('th',                    '$2a$10$gnFBAqtbIg3OT5IBMxq46.x/gELrHsXhAEj4IPla3BtZTks9kta4K', 'Talento Humano', TRUE),
    ('sistemas',              '$2a$10$gnFBAqtbIg3OT5IBMxq46.x/gELrHsXhAEj4IPla3BtZTks9kta4K', 'Sistemas', TRUE),
    ('operaciones',           '$2a$10$gnFBAqtbIg3OT5IBMxq46.x/gELrHsXhAEj4IPla3BtZTks9kta4K', 'Coordinacion de Operaciones', TRUE),
    ('basculas',              '$2a$10$gnFBAqtbIg3OT5IBMxq46.x/gELrHsXhAEj4IPla3BtZTks9kta4K', 'Coordinacion de Documentacion y Bascula', TRUE),
    ('contabilidad',          '$2a$10$gnFBAqtbIg3OT5IBMxq46.x/gELrHsXhAEj4IPla3BtZTks9kta4K', 'Coordinacion de Contabilidad', TRUE),
    ('compras',               '$2a$10$gnFBAqtbIg3OT5IBMxq46.x/gELrHsXhAEj4IPla3BtZTks9kta4K', 'Coordinacion de Compras y Almacen', TRUE),
    ('hseq',                  '$2a$10$gnFBAqtbIg3OT5IBMxq46.x/gELrHsXhAEj4IPla3BtZTks9kta4K', 'Coordinacion HSEQ', TRUE),
    ('seguridad',             '$2a$10$gnFBAqtbIg3OT5IBMxq46.x/gELrHsXhAEj4IPla3BtZTks9kta4K', 'Coordinacion de Seguridad', TRUE),
    ('zonafranca',            '$2a$10$gnFBAqtbIg3OT5IBMxq46.x/gELrHsXhAEj4IPla3BtZTks9kta4K', 'Zona Franca', TRUE),
    ('serviciosgenerales',    '$2a$10$gnFBAqtbIg3OT5IBMxq46.x/gELrHsXhAEj4IPla3BtZTks9kta4K', 'Coordinacion de Servicios Generales', TRUE),
    ('mantenimiento',         '$2a$10$gnFBAqtbIg3OT5IBMxq46.x/gELrHsXhAEj4IPla3BtZTks9kta4K', 'Coordinacion de Mantenimiento', TRUE)
ON CONFLICT (username) DO UPDATE
SET password_hash = EXCLUDED.password_hash,
    activo = TRUE,
    nombre_completo = EXCLUDED.nombre_completo;

INSERT INTO usuario_rol (usuario_id, rol)
SELECT u.id, v.rol
FROM (VALUES
    ('th',                 'TALENTO_HUMANO'),
    ('sistemas',           'ADMIN'),
    ('operaciones',        'COORD_OPERACIONES'),
    ('basculas',           'COORD_AREA'),
    ('contabilidad',       'COORD_AREA'),
    ('compras',            'COORD_AREA'),
    ('hseq',               'COORD_AREA'),
    ('seguridad',          'COORD_AREA'),
    ('zonafranca',         'COORD_AREA'),
    ('serviciosgenerales', 'COORD_AREA'),
    ('mantenimiento',      'COORD_AREA')
) AS v(username, rol)
JOIN usuario u ON u.username = v.username
ON CONFLICT DO NOTHING;

INSERT INTO usuario_area (usuario_id, area_id)
SELECT u.id, a.id
FROM (VALUES
    ('operaciones',        'OPE'),
    ('basculas',            'ADU'),
    ('contabilidad',       'CON'),
    ('compras',            'CYA'),
    ('hseq',               'HSEQ'),
    ('seguridad',           'SEG'),
    ('zonafranca',          'ZFR'),
    ('serviciosgenerales',  'SGE'),
    ('mantenimiento',       'MAN')
) AS v(username, area_codigo)
JOIN usuario u ON u.username = v.username
JOIN area a ON a.codigo = v.area_codigo
ON CONFLICT DO NOTHING;
