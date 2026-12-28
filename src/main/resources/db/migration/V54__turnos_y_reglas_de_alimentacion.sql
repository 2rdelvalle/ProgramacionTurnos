-- Turnos administrativos y rotativos informados por Mardique.
-- Las horas de turno se almacenan con el desfase histórico UTC+5 usado por
-- el catálogo existente; la configuración de alimentación conserva hora local.
INSERT INTO turno (codigo, nombre, hora_inicio, hora_fin, hora_fin_lunes_martes, permite_doce_horas, activo)
VALUES
    ('ADMIN_07_16', 'Administrativo · 07:00 a 16:00 (lunes y martes hasta 17:00)', TIME '12:00', TIME '21:00', TIME '22:00', FALSE, TRUE),
    ('ROT_A_07_19', 'Turno A · 07:00 a 19:00', TIME '12:00', TIME '00:00', NULL, TRUE, TRUE),
    ('ROT_B_16_23', 'Turno B tarde · 16:00 a 23:00', TIME '21:00', TIME '04:00', NULL, FALSE, TRUE),
    ('ROT_B_19_07', 'Turno B noche · 19:00 a 07:00', TIME '00:00', TIME '12:00', NULL, TRUE, TRUE)
ON CONFLICT (codigo) DO UPDATE SET
    nombre = EXCLUDED.nombre,
    hora_inicio = EXCLUDED.hora_inicio,
    hora_fin = EXCLUDED.hora_fin,
    hora_fin_lunes_martes = EXCLUDED.hora_fin_lunes_martes,
    permite_doce_horas = EXCLUDED.permite_doce_horas,
    activo = TRUE;

-- La regla de merienda es salida 19:00. Cena debe cubrir las dos entradas
-- informadas (16:00 y 19:00); la aplicación lee cena y cena_secundaria.
ALTER TABLE configuracion_alimentacion
    ADD COLUMN cena_secundaria TIME;

UPDATE configuracion_alimentacion
   SET merienda = TIME '19:00',
       cena = TIME '16:00',
       cena_secundaria = TIME '19:00'
 WHERE id = 1;
