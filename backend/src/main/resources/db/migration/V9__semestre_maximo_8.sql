-- Las carreras duran como máximo 8 semestres: el rango válido pasa de 1-12 a 1-8.
-- Primero se ajustan los registros existentes que superen el nuevo máximo.
UPDATE usuarios SET semestre = 8 WHERE semestre > 8;

ALTER TABLE usuarios DROP CONSTRAINT IF EXISTS usuarios_semestre_check;
ALTER TABLE usuarios ADD CONSTRAINT usuarios_semestre_check CHECK (semestre BETWEEN 1 AND 8);
