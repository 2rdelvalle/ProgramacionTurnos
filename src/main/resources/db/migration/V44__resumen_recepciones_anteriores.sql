-- Conserva recepciones anteriores en el resumen, sin inventar responsables faltantes.
INSERT INTO resumen_recepcion(dia,tipo,referencia_id,descripcion,responsable,resultado,motivo,recibido_en,registrado_por)
SELECT l.fecha,'ALIMENTACION',l.id,l.tipo,coalesce(c.nombres || ' ' || c.apellidos,'Responsable no registrado'),l.estado_entrega,
 coalesce(l.observacion_recepcion,'Sin comentario registrado'),l.recibido_en,'Registro anterior'
FROM lista_alimentacion l LEFT JOIN colaborador c ON c.id=l.responsable_id
WHERE l.estado_entrega IN ('RECIBIDA','CON_NOVEDAD') AND l.recibido_en IS NOT NULL
ON CONFLICT(tipo,referencia_id) DO NOTHING;
INSERT INTO resumen_recepcion(dia,tipo,referencia_id,descripcion,responsable,resultado,motivo,recibido_en,registrado_por)
SELECT v.salida::date,'TRANSPORTE',v.id,vh.placa,coalesce(c.nombres || ' ' || c.apellidos,'Responsable no registrado'),v.estado_ruta,
 coalesce(v.observacion_entrega,'Sin comentario registrado'),v.entregado_en,'Registro anterior'
FROM viaje_transporte v JOIN vehiculo vh ON vh.id=v.vehiculo_id LEFT JOIN colaborador c ON c.id=v.responsable_recepcion_id
WHERE v.estado_ruta IN ('ENTREGADO','CON_NOVEDAD') AND v.entregado_en IS NOT NULL
ON CONFLICT(tipo,referencia_id) DO NOTHING;
