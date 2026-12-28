-- Normaliza títulos de las áreas no operativas a cargos comunes y compartidos.
-- Se excluyen OPE y cualquier cargo cuyo nombre mencione Operaciones para no
-- alterar los cargos propios de la operación portuaria.
INSERT INTO cargo (nombre, activo) VALUES
    ('ANALISTA', TRUE),
    ('APRENDIZ', TRUE),
    ('ASISTENTE', TRUE),
    ('AUXILIAR', TRUE),
    ('ALMACENISTA', TRUE),
    ('COORDINADOR', TRUE),
    ('GESTOR', TRUE),
    ('INSPECTOR', TRUE),
    ('JEFE', TRUE),
    ('OFICIAL', TRUE),
    ('PLANEADOR', TRUE),
    ('PROFESIONAL', TRUE),
    ('SUPERVISOR', TRUE),
    ('TÉCNICO', TRUE)
ON CONFLICT (nombre) DO UPDATE SET activo = TRUE;

-- Reasigna personas de las demás áreas sin cambiar el cargo de ninguna
-- persona de Operaciones ni los títulos que explícitamente mencionen esa área.
UPDATE colaborador persona
   SET cargo_id = comun.id
  FROM area area_persona
  JOIN cargo anterior ON TRUE
  JOIN cargo comun ON comun.nombre = CASE
      WHEN upper(anterior.nombre) LIKE 'ANALISTA%' THEN 'ANALISTA'
      WHEN upper(anterior.nombre) LIKE 'PRACTICANTE%' OR upper(anterior.nombre) LIKE 'APRENDIZ%' THEN 'APRENDIZ'
      WHEN upper(anterior.nombre) LIKE 'ASISTENTE%' THEN 'ASISTENTE'
      WHEN upper(anterior.nombre) LIKE 'AUXILIAR%' THEN 'AUXILIAR'
      WHEN upper(anterior.nombre) LIKE 'ALMACENISTA%' THEN 'ALMACENISTA'
      WHEN upper(anterior.nombre) LIKE 'COORDINADOR%' OR upper(anterior.nombre) LIKE 'COORDINADORA%' THEN 'COORDINADOR'
      WHEN upper(anterior.nombre) LIKE 'GESTOR%' THEN 'GESTOR'
      WHEN upper(anterior.nombre) LIKE 'INSPECTOR%' THEN 'INSPECTOR'
      WHEN upper(anterior.nombre) LIKE 'JEFE%' THEN 'JEFE'
      WHEN upper(anterior.nombre) LIKE 'OFICIAL%' THEN 'OFICIAL'
      WHEN upper(anterior.nombre) LIKE 'PLANEADOR%' THEN 'PLANEADOR'
      WHEN upper(anterior.nombre) LIKE 'PROFESIONAL%' THEN 'PROFESIONAL'
      WHEN upper(anterior.nombre) LIKE 'SUPERVISOR%' THEN 'SUPERVISOR'
      WHEN upper(anterior.nombre) LIKE 'TÉCNICO%' OR upper(anterior.nombre) LIKE 'TECNICO%' THEN 'TÉCNICO'
      ELSE NULL
  END
 WHERE persona.area_id = area_persona.id
   AND persona.cargo_id = anterior.id
   AND area_persona.codigo NOT IN ('OPE', 'OYM')
   AND upper(anterior.nombre) NOT LIKE '%OPERACIONES%'
   AND upper(anterior.nombre) NOT LIKE '%OPERACIÓN%'
   AND upper(anterior.nombre) LIKE ANY (ARRAY[
       'ANALISTA%', 'PRACTICANTE%', 'APRENDIZ%', 'ASISTENTE%', 'AUXILIAR%',
       'ALMACENISTA%', 'COORDINADOR%', 'COORDINADORA%', 'GESTOR%', 'INSPECTOR%',
       'JEFE%', 'OFICIAL%', 'PLANEADOR%', 'PROFESIONAL%', 'SUPERVISOR%', 'TÉCNICO%', 'TECNICO%'
   ]);

-- Cada cargo general queda disponible en todas las áreas activas excepto las
-- áreas de Operaciones; las asociaciones de cargos operativos se conservan.
INSERT INTO cargo_area (cargo_id, area_id)
SELECT cargo.id, area.id
  FROM cargo
 CROSS JOIN area
 WHERE cargo.nombre IN ('ANALISTA', 'APRENDIZ', 'ASISTENTE', 'AUXILIAR', 'ALMACENISTA',
                        'COORDINADOR', 'GESTOR', 'INSPECTOR', 'JEFE', 'OFICIAL',
                        'PLANEADOR', 'PROFESIONAL', 'SUPERVISOR', 'TÉCNICO')
   AND area.activa
   AND area.codigo NOT IN ('OPE', 'OYM')
ON CONFLICT DO NOTHING;

-- Retira del selector compartido las variantes antiguas ya sustituidas.
DELETE FROM cargo_area relacion
 USING cargo titulo, area area_cargo
 WHERE relacion.cargo_id = titulo.id
   AND relacion.area_id = area_cargo.id
   AND titulo.nombre NOT IN ('ANALISTA', 'APRENDIZ', 'ASISTENTE', 'AUXILIAR', 'ALMACENISTA',
                             'COORDINADOR', 'GESTOR', 'INSPECTOR', 'JEFE', 'OFICIAL',
                             'PLANEADOR', 'PROFESIONAL', 'SUPERVISOR', 'TÉCNICO')
   AND area_cargo.codigo NOT IN ('OPE', 'OYM')
   AND upper(titulo.nombre) NOT LIKE '%OPERACIONES%'
   AND upper(titulo.nombre) NOT LIKE '%OPERACIÓN%'
   AND upper(titulo.nombre) LIKE ANY (ARRAY[
       'ANALISTA%', 'PRACTICANTE%', 'APRENDIZ%', 'ASISTENTE%', 'AUXILIAR%',
       'ALMACENISTA%', 'COORDINADOR%', 'COORDINADORA%', 'GESTOR%', 'INSPECTOR%',
       'JEFE%', 'OFICIAL%', 'PLANEADOR%', 'PROFESIONAL%', 'SUPERVISOR%', 'TÉCNICO%', 'TECNICO%'
   ]);

-- Las variantes antiguas quedan inactivas solo si ya no las usa nadie y no
-- pertenecen a asociaciones operativas. El historial conserva sus filas.
UPDATE cargo titulo
   SET activo = FALSE
 WHERE upper(titulo.nombre) NOT LIKE '%OPERACIONES%'
   AND upper(titulo.nombre) NOT LIKE '%OPERACIÓN%'
   AND titulo.nombre NOT IN ('ANALISTA', 'APRENDIZ', 'ASISTENTE', 'AUXILIAR', 'ALMACENISTA',
                             'COORDINADOR', 'GESTOR', 'INSPECTOR', 'JEFE', 'OFICIAL',
                             'PLANEADOR', 'PROFESIONAL', 'SUPERVISOR', 'TÉCNICO')
   AND upper(titulo.nombre) LIKE ANY (ARRAY[
       'ANALISTA%', 'PRACTICANTE%', 'APRENDIZ%', 'ASISTENTE%', 'AUXILIAR%',
       'ALMACENISTA%', 'COORDINADOR%', 'COORDINADORA%', 'GESTOR%', 'INSPECTOR%',
       'JEFE%', 'OFICIAL%', 'PLANEADOR%', 'PROFESIONAL%', 'SUPERVISOR%', 'TÉCNICO%', 'TECNICO%'
   ])
   AND NOT EXISTS (SELECT 1 FROM colaborador persona WHERE persona.cargo_id = titulo.id)
   AND NOT EXISTS (
       SELECT 1 FROM cargo_area relacion JOIN area a ON a.id = relacion.area_id
        WHERE relacion.cargo_id = titulo.id AND a.codigo IN ('OPE', 'OYM')
   );
