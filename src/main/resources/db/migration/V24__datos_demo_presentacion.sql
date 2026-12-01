-- ---------------------------------------------------------------------
-- Datos de presentacion
--
-- Pantallas de horas, alimentacion y transporte no pueden verse vacias en
-- la demo. Esta migracion:
--   1) Reconstruye las horas ejecutadas de las programaciones cerradas
--      que quedaron sin fila (se debio confirmar antes de cerrar).
--   2) Siembra horas extra directas de dias pasados para los ocho
--      colaboradores de demostracion.
--   3) Crea meriendas y cenas de dias pasados, y una del dia de hoy.
--   4) Crea salidas de transporte realizadas con sus pasajeros y una
--      salida ya programada de manana.
--
-- Todo en texto sin acentos (el motor no procesa escapes unicode en los
-- literales) y con fechas de octubre/septiembre de 2026, meses que las
-- pruebas ya no tocan.
-- ---------------------------------------------------------------------

-- 1) Reparacion de programaciones CERRADA sin su fila de horas.
INSERT INTO hora_extra_ejecutada
    (programacion_id, colaborador_id, fecha, tipo_hora, horas,
     registrado_por, observacion, created_at)
SELECT p.id,
       p.colaborador_id,
       p.inicio_programado::date,
       CASE WHEN EXTRACT(HOUR FROM p.inicio_programado) >= 19
            THEN 'EXTRA_NOCTURNA'
            ELSE 'EXTRA_DIURNA'
       END,
       COALESCE(p.horas_ajustadas, p.horas_programadas),
       COALESCE(p.revisor_id, p.solicitante_id, 1),
       'Registro reconstruido: horas confirmadas antes de cerrar',
       now()
FROM programacion_extendido p
WHERE p.estado = 'CERRADA'
  AND NOT EXISTS (SELECT 1 FROM hora_extra_ejecutada h
                  WHERE h.programacion_id = p.id);

-- 2) Horas extra directas (sin programacion) de dias pasados.
--    Solo se insertan si el colaborador y el usuario existen: en una base
--    nueva (QA/CI) esos ids de demostracion no existen y la FK fallaria.
INSERT INTO hora_extra_ejecutada
    (colaborador_id, fecha, tipo_hora, horas, registrado_por, observacion, created_at)
SELECT d.colaborador_id, d.fecha, d.tipo_hora, d.horas, d.registrado_por, d.observacion, d.created_at
FROM (VALUES
    (17, DATE '2026-10-05', 'EXTRA_DIURNA',           4.00, 1, 'Horas extra de demostracion', now()),
    (17, DATE '2026-09-22', 'EXTRA_DIURNA',           4.00, 1, 'Horas extra de demostracion', now()),
    (18, DATE '2026-10-06', 'EXTRA_DIURNA',           8.00, 1, 'Horas extra de demostracion', now()),
    (18, DATE '2026-09-23', 'EXTRA_DIURNA',           6.00, 1, 'Horas extra de demostracion', now()),
    (19, DATE '2026-10-07', 'EXTRA_DIURNA',           8.00, 1, 'Horas extra de demostracion', now()),
    (19, DATE '2026-10-09', 'EXTRA_NOCTURNA',         4.00, 1, 'Horas extra de demostracion', now()),
    (19, DATE '2026-09-24', 'EXTRA_DIURNA',           6.00, 1, 'Horas extra de demostracion', now()),
    (20, DATE '2026-10-08', 'EXTRA_DIURNA',          10.00, 1, 'Horas extra de demostracion', now()),
    (20, DATE '2026-10-12', 'EXTRA_DIURNA',           8.00, 1, 'Horas extra de demostracion', now()),
    (20, DATE '2026-10-11', 'EXTRA_DOMINICAL_DIURNA', 4.00, 1, 'Horas extra de demostracion', now()),
    (20, DATE '2026-09-25', 'EXTRA_DIURNA',           8.00, 1, 'Horas extra de demostracion', now()),
    (24, DATE '2026-10-10', 'EXTRA_DIURNA',           5.00, 1, 'Horas extra de demostracion', now()),
    (24, DATE '2026-10-02', 'EXTRA_DIURNA',           4.00, 1, 'Horas extra de demostracion', now()),
    (21, DATE '2026-10-06', 'EXTRA_DIURNA',           6.00, 1, 'Horas extra de demostracion', now()),
    (21, DATE '2026-10-10', 'EXTRA_DIURNA',           4.00, 1, 'Horas extra de demostracion', now()),
    (22, DATE '2026-10-07', 'EXTRA_DIURNA',           8.00, 1, 'Horas extra de demostracion', now()),
    (22, DATE '2026-09-29', 'EXTRA_DIURNA',           5.00, 1, 'Horas extra de demostracion', now()),
    (23, DATE '2026-10-08', 'EXTRA_DIURNA',           4.00, 1, 'Horas extra de demostracion', now()),
    (23, DATE '2026-10-11', 'EXTRA_DOMINICAL_DIURNA', 6.00, 1, 'Horas extra de demostracion', now()),
    (23, DATE '2026-09-30', 'EXTRA_DIURNA',           4.00, 1, 'Horas extra de demostracion', now())
) AS d(colaborador_id, fecha, tipo_hora, horas, registrado_por, observacion, created_at)
WHERE EXISTS (SELECT 1 FROM colaborador c WHERE c.id = d.colaborador_id)
  AND EXISTS (SELECT 1 FROM usuario u WHERE u.id = d.registrado_por);

-- 3) Meriendas y cenas de dias pasados (mas la del dia de hoy). Si la
--    lista de ese dia y tipo ya existe se reutiliza; cada miembro entra
--    una sola vez (unico lista + colaborador).
DO $$
DECLARE
    fila RECORD;
    lista BIGINT;
BEGIN
    FOR fila IN
        SELECT * FROM (VALUES
            (DATE '2026-10-08', 'CENA',     18, 1),
            (DATE '2026-10-08', 'CENA',     20, 1),
            (DATE '2026-10-08', 'CENA',     22, 2),
            (DATE '2026-10-09', 'MERIENDA', 17, 1),
            (DATE '2026-10-09', 'MERIENDA', 21, 2),
            (DATE '2026-10-09', 'MERIENDA', 23, 2),
            (DATE '2026-10-11', 'CENA',     20, 1),
            (DATE '2026-10-11', 'CENA',     24, 1),
            (DATE '2026-10-11', 'CENA',     22, 2),
            (DATE '2026-10-12', 'MERIENDA', 19, 1),
            (DATE '2026-10-12', 'MERIENDA', 24, 1),
            (DATE '2026-10-12', 'MERIENDA', 23, 2),
            (DATE '2026-10-14', 'MERIENDA', 19, 1),
            (DATE '2026-10-14', 'MERIENDA', 24, 1),
            (DATE '2026-10-15', 'MERIENDA', 17, 1),
            (DATE '2026-10-15', 'MERIENDA', 18, 1),
            (DATE '2026-10-15', 'MERIENDA', 21, 2)
        ) AS s(fecha, tipo, colab, area)
    LOOP
        -- En una base nueva los ids de demostracion no existen: se omite la fila.
        CONTINUE WHEN NOT EXISTS (SELECT 1 FROM colaborador WHERE id = fila.colab)
                   OR NOT EXISTS (SELECT 1 FROM area WHERE id = fila.area)
                   OR NOT EXISTS (SELECT 1 FROM usuario WHERE id = 1);

        SELECT l.id INTO lista
        FROM lista_alimentacion l
        WHERE l.fecha = fila.fecha AND l.tipo = fila.tipo
        ORDER BY l.id
        LIMIT 1;

        IF lista IS NULL THEN
            INSERT INTO lista_alimentacion (fecha, tipo, creado_por, created_at)
            VALUES (fila.fecha, fila.tipo, 1, now())
            RETURNING id INTO lista;
        END IF;

        INSERT INTO lista_alimentacion_persona (lista_id, colaborador_id, area_id)
        VALUES (lista, fila.colab, fila.area)
        ON CONFLICT DO NOTHING;
    END LOOP;
END $$;

-- 4) Transportes: cuatro salidas ya realizadas con gente y una de
--    manana ya asignada. La salva reutiliza la salida si ya existe.
DO $$
DECLARE
    fila RECORD;
    viaje BIGINT;
BEGIN
    FOR fila IN
        SELECT * FROM (VALUES
            (TIMESTAMP '2026-10-09 05:30:00', 862,   1, 'REALIZADO',  17),
            (TIMESTAMP '2026-10-09 05:30:00', 862,   1, 'REALIZADO',  20),
            (TIMESTAMP '2026-10-09 05:30:00', 862,   1, 'REALIZADO',  24),
            (TIMESTAMP '2026-10-11 16:30:00', 861,   1, 'REALIZADO',  21),
            (TIMESTAMP '2026-10-11 16:30:00', 861,   1, 'REALIZADO',  22),
            (TIMESTAMP '2026-10-11 16:30:00', 861,   1, 'REALIZADO',  23),
            (TIMESTAMP '2026-10-12 14:00:00', 497, 453, 'REALIZADO',  20),
            (TIMESTAMP '2026-10-12 14:00:00', 497, 453, 'REALIZADO',  24),
            (TIMESTAMP '2026-10-13 05:30:00',   1,   1, 'REALIZADO',  17),
            (TIMESTAMP '2026-10-13 05:30:00',   1,   1, 'REALIZADO',  18),
            (TIMESTAMP '2026-10-13 05:30:00',   1,   1, 'REALIZADO',  19),
            (TIMESTAMP '2026-10-16 05:30:00', 863,   1, 'PROGRAMADO', 17),
            (TIMESTAMP '2026-10-16 05:30:00', 863,   1, 'PROGRAMADO', 18)
        ) AS s(salida, vehiculo, destino, estado, colab)
    LOOP
        -- En una base nueva los ids de demostracion no existen: se omite la fila.
        CONTINUE WHEN NOT EXISTS (SELECT 1 FROM colaborador WHERE id = fila.colab)
                   OR NOT EXISTS (SELECT 1 FROM vehiculo WHERE id = fila.vehiculo)
                   OR NOT EXISTS (SELECT 1 FROM destino WHERE id = fila.destino)
                   OR NOT EXISTS (SELECT 1 FROM usuario WHERE id = 1);

        SELECT v.id INTO viaje
        FROM viaje_transporte v
        WHERE v.salida = fila.salida
          AND v.vehiculo_id = fila.vehiculo
          AND v.estado <> 'CANCELADO'
        ORDER BY v.id
        LIMIT 1;

        IF viaje IS NULL THEN
            INSERT INTO viaje_transporte (salida, vehiculo_id, destino_id, estado, creado_por, created_at)
            VALUES (fila.salida, fila.vehiculo, fila.destino, fila.estado, 1, now())
            RETURNING id INTO viaje;
        END IF;

        INSERT INTO viaje_pasajero (viaje_id, colaborador_id)
        VALUES (viaje, fila.colab)
        ON CONFLICT DO NOTHING;
    END LOOP;
END $$;
