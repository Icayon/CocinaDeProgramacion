-- V5: estudios de un alumno para su profesor.
-- Los escribe Gemini a partir de datos agregados (por tipo de error, paso, concepto y receta) o, si Gemini
-- falla, el servidor solo con esos datos. Ayudan al profesor a decidir: las recomendaciones son opciones.
-- Tabla normal (no hypertable): se crean pocos, solo cuando el profesor los pide.

CREATE TABLE estudios (
    id              uuid        PRIMARY KEY,
    alumno_id       uuid        NOT NULL REFERENCES usuarios (id),
    profesor_id     uuid        NOT NULL REFERENCES usuarios (id),
    -- gemini: lo ha escrito Gemini; datos: calculado sin IA porque Gemini falló o respondió mal.
    origen          text        NOT NULL CHECK (origen IN ('gemini', 'datos')),
    resumen         text        NOT NULL,
    -- Listas de textos (["...", "..."]).
    dificultades    jsonb       NOT NULL,
    fortalezas      jsonb       NOT NULL,
    recomendaciones jsonb       NOT NULL,
    -- Los datos agregados con los que se hizo el estudio, para poder revisarlo después.
    datos           jsonb       NOT NULL,
    creado_en       timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX estudios_alumno ON estudios (alumno_id, creado_en DESC);
