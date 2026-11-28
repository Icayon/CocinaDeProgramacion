-- V4: el tutor. Instrucciones del profesor para la IA y pistas dadas a cada alumno.

-- Lo que el profesor le dice a la IA sobre cómo enseñar a un alumno ("le cuesta leer, frases cortas").
-- Vale la más reciente de cada alumno; las anteriores se quedan como historial.
-- En esta fase el servidor solo las lee: el endpoint para escribirlas llega en la fase siguiente.
CREATE TABLE instrucciones_profesor (
    id          uuid        PRIMARY KEY DEFAULT gen_random_uuid(),
    alumno_id   uuid        NOT NULL REFERENCES usuarios (id),
    profesor_id uuid        NOT NULL REFERENCES usuarios (id),
    texto       text        NOT NULL CHECK (length(trim(texto)) > 0),
    creado_en   timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX instrucciones_profesor_alumno ON instrucciones_profesor (alumno_id, creado_en DESC);

-- Cada pista que recibe un alumno, para el profesor y para ver cuánto ayuda.
-- Hypertable sobre creado_en: la clave primaria debe incluir creado_en.
CREATE TABLE pistas (
    id         uuid        NOT NULL,
    alumno_id  uuid        NOT NULL REFERENCES usuarios (id),
    receta_id  text        NOT NULL,
    -- Intento fallido sobre el que se dio la pista (sin clave foránea: intentos es una hypertable).
    intento_id uuid        NOT NULL,
    -- 1: pregunta general; 2: sobre el tipo de error; 3: qué paso revisar.
    nivel      smallint    NOT NULL CHECK (nivel BETWEEN 1 AND 3),
    texto      text        NOT NULL,
    concepto   text,
    -- gemini: la ha escrito Gemini; predefinida: Gemini falló, tardó o la pista se descartó.
    origen     text        NOT NULL CHECK (origen IN ('gemini', 'predefinida')),
    creado_en  timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (id, creado_en)
);
SELECT create_hypertable('pistas', by_range('creado_en'));
CREATE INDEX pistas_alumno_receta ON pistas (alumno_id, receta_id, creado_en DESC);
