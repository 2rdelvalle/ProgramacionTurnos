-- Turno nocturno de 23:00 a 07:00. Las horas se escriben con el desfase
-- UTC+5 que usa el catálogo de turnos en las migraciones SQL existentes.
INSERT INTO turno (codigo, nombre, hora_inicio, hora_fin, hora_fin_lunes_martes, permite_doce_horas, activo)
VALUES ('TNOCHE_23', 'Noche 11:00 pm – 7:00 am', TIME '04:00', TIME '12:00', NULL, FALSE, TRUE)
ON CONFLICT (codigo) DO UPDATE SET
    nombre = EXCLUDED.nombre,
    hora_inicio = EXCLUDED.hora_inicio,
    hora_fin = EXCLUDED.hora_fin,
    hora_fin_lunes_martes = NULL,
    permite_doce_horas = FALSE,
    activo = TRUE;
