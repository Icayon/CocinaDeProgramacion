-- V7: misiones personales, hechas por un profesor para UN alumno (con Gemini o, si falla, con plantillas).
-- Mientras son borrador solo las ve el profesor; al publicarlas, el alumno las juega como las de levels/.
-- Tabla normal (no hypertable): se crean pocas, solo cuando el profesor las pide.

CREATE TABLE misiones_personales (
    -- "personal_" + 8 hexadecimales: es también el id de la receta (intentos.receta_id, pistas.receta_id).
    id           text        PRIMARY KEY,
    alumno_id    uuid        NOT NULL REFERENCES usuarios (id),
    profesor_id  uuid        NOT NULL REFERENCES usuarios (id),
    -- estudio: Gemini a partir de los datos del alumno; plantilla: sin IA (Gemini falló);
    -- profesor: Gemini a partir de lo que ha descrito el profesor.
    origen       text        NOT NULL CHECK (origen IN ('estudio', 'plantilla', 'profesor')),
    estado       text        NOT NULL CHECK (estado IN ('borrador', 'publicada')),
    titulo       text        NOT NULL,
    -- El nivel completo, como un archivo de levels/: {receta, programaInicial, solucion}.
    nivel        jsonb       NOT NULL,
    -- El borrador sencillo del que sale el nivel (lo que escribe la IA), para poder retocarlo.
    borrador     jsonb       NOT NULL,
    creada_en    timestamptz NOT NULL DEFAULT now(),
    publicada_en timestamptz
);
CREATE INDEX misiones_personales_alumno ON misiones_personales (alumno_id, estado);
