-- El piloto permite identificar internamente a cada colaborador por su ID,
-- sin inventar cedulas. Los documentos informados conservan su unicidad.
ALTER TABLE colaborador ALTER COLUMN documento DROP NOT NULL;
UPDATE colaborador SET documento = NULL WHERE trim(documento) = '';
