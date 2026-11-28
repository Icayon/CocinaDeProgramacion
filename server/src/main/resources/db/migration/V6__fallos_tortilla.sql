-- V6: fallos del mundo "tortilla".
-- 1. Los tipos de error nuevos del simulador. El CHECK de V3 no tiene nombre propio: PostgreSQL lo
--    llamó fallos_tipo_error_check.
-- 2. bloque: dónde falla el programa, como lo ve el alumno ("6.1" = primer bloque dentro del sexto).
--    Con bucles, el índice del paso cambia según cuántas vueltas dé cada alumno; el bloque no.
--    Nulo en objetivo_no_cumplido y en los fallos guardados antes de esta migración.

ALTER TABLE fallos DROP CONSTRAINT fallos_tipo_error_check;
ALTER TABLE fallos ADD CONSTRAINT fallos_tipo_error_check CHECK (tipo_error IN (
    'instruccion_desconocida', 'precondicion_no_cumplida', 'vaso_derramado',
    'vaso_roto', 'objetivo_no_cumplido',
    'lugar_equivocado', 'manos_ocupadas', 'objeto_no_disponible',
    'comida_quemada', 'tortilla_rota', 'bucle_sin_fin'));

ALTER TABLE fallos ADD COLUMN bloque text;
