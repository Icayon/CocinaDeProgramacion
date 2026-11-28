-- V2: usuarios (alumnos y profesores).
-- Pueden entrar con usuario y contraseña (login de prueba) o, más adelante, con Auth0.
-- Los usuarios de prueba NO se crean aquí: los crea el servidor al arrancar si
-- LOGIN_PRUEBA_ACTIVO=true (ver docs/USUARIOS_PRUEBA.md).

CREATE TABLE usuarios (
    id              uuid        PRIMARY KEY DEFAULT gen_random_uuid(),
    nombre_usuario  text        NOT NULL UNIQUE,
    nombre_visible  text        NOT NULL,
    rol             text        NOT NULL CHECK (rol IN ('alumno', 'profesor')),
    -- Hash bcrypt. Nulo para los usuarios que solo entran con Auth0.
    hash_contrasena text,
    -- Identificador de Auth0 ("sub" del token). Nulo mientras no se use Auth0.
    auth0_sub       text        UNIQUE,
    creado_en       timestamptz NOT NULL DEFAULT now(),
    -- Todo usuario necesita al menos una forma de entrar.
    CONSTRAINT usuarios_forma_de_entrar CHECK (hash_contrasena IS NOT NULL OR auth0_sub IS NOT NULL)
);
