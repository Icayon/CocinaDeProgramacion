-- V3: intentos de los alumnos y sus fallos.
-- Las dos son hypertables de TimescaleDB particionadas por creado_en: casi todas las consultas
-- serán "lo de este alumno en esta receta, ordenado por tiempo".
-- En una hypertable la clave primaria debe incluir la columna de tiempo (creado_en).

CREATE TABLE intentos (
    id         uuid        NOT NULL,
    alumno_id  uuid        NOT NULL REFERENCES usuarios (id),
    -- Id de la receta (levels/<id>.json). Las recetas viven en archivos, no en la base de datos.
    receta_id  text        NOT NULL,
    -- El programa tal como lo ejecutó el servidor y la traza que devolvió el simulador.
    programa   jsonb       NOT NULL,
    traza      jsonb       NOT NULL,
    exito      boolean     NOT NULL,
    creado_en  timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (id, creado_en)
);
SELECT create_hypertable('intentos', by_range('creado_en'));
CREATE INDEX intentos_alumno_receta ON intentos (alumno_id, receta_id, creado_en DESC);

-- Un fallo por cada intento que no cumple el objetivo.
-- Sin clave foránea a intentos: TimescaleDB no las admite bien entre hypertables.
-- El servidor guarda el intento y su fallo en la misma transacción y con el mismo creado_en.
CREATE TABLE fallos (
    intento_id uuid        NOT NULL,
    alumno_id  uuid        NOT NULL REFERENCES usuarios (id),
    receta_id  text        NOT NULL,
    tipo_error text        NOT NULL CHECK (tipo_error IN (
        'instruccion_desconocida', 'precondicion_no_cumplida', 'vaso_derramado',
        'vaso_roto', 'objetivo_no_cumplido')),
    -- Índice del paso que falló; nulo en objetivo_no_cumplido.
    paso       integer,
    mensaje    text        NOT NULL,
    -- Concepto de la receta con el que tiene que ver el fallo (secuencia, precondiciones...).
    concepto   text,
    creado_en  timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (intento_id, creado_en)
);
SELECT create_hypertable('fallos', by_range('creado_en'));
CREATE INDEX fallos_alumno_receta ON fallos (alumno_id, receta_id, creado_en DESC);
