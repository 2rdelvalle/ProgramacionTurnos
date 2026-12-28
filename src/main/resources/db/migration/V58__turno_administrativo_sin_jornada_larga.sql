-- El turno administrativo no tiene una jornada extendida de 12 horas.
-- Se conserva el horario 07:00–16:00, con salida especial 17:00 lunes y martes.
UPDATE turno
   SET permite_doce_horas = FALSE
 WHERE codigo = 'ADMIN_07_16'
   AND permite_doce_horas IS DISTINCT FROM FALSE;
