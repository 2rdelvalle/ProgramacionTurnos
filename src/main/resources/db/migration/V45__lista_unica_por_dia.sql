-- Una cabecera por tipo y fecha; el resumen conserva las recepciones originales.
CREATE TEMP TABLE fusion_listas ON COMMIT DROP AS SELECT id,min(id) OVER(PARTITION BY fecha,tipo) AS principal FROM lista_alimentacion;
DELETE FROM lista_alimentacion_persona a USING lista_alimentacion_persona b,fusion_listas fa,fusion_listas fb
WHERE a.lista_id=fa.id AND b.lista_id=fb.id AND fa.principal=fb.principal AND a.colaborador_id=b.colaborador_id AND a.id>b.id;
UPDATE lista_alimentacion_persona p SET lista_id=f.principal FROM fusion_listas f WHERE p.lista_id=f.id AND f.id<>f.principal;
DELETE FROM lista_alimentacion l USING fusion_listas f WHERE l.id=f.id AND f.id<>f.principal;
CREATE UNIQUE INDEX uq_alimentacion_dia_tipo ON lista_alimentacion(fecha,tipo);
