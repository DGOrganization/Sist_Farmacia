-- =====================================================================
-- Sistema Farmacia (escritorio) — Mejoras 2026
-- Aplicar DESPUÉS de bd_SistFarmaciaRespaldo.sql y bd_SistFarmaciaFunciones.sql.
-- Es idempotente: puede ejecutarse más de una vez.
-- Requiere PostgreSQL 13 o superior (pgcrypto es extensión confiable).
-- =====================================================================

-- ---------------------------------------------------------------------
-- 1. Contraseñas: de MD5 con sal fija a bcrypt
--    MD5 se rompe en segundos con hardware actual. Las claves existentes
--    se convierten a bcrypt automáticamente la próxima vez que el usuario
--    inicia sesión con éxito (no hace falta conocerlas ni reiniciarlas).
-- ---------------------------------------------------------------------
CREATE EXTENSION IF NOT EXISTS pgcrypto;

ALTER TABLE public.admin_usuarios ALTER COLUMN clave TYPE varchar(100);

CREATE OR REPLACE FUNCTION public.login(usuario character varying, pass character varying)
  RETURNS boolean AS
$BODY$
DECLARE
    hash_actual varchar;
BEGIN
    SELECT clave INTO hash_actual
    FROM admin_usuarios
    WHERE nickname = usuario AND estado = TRUE;

    IF hash_actual IS NULL OR pass IS NULL THEN
        RETURN FALSE;
    END IF;

    -- Clave ya migrada a bcrypt.
    IF hash_actual LIKE '$2%' THEN
        RETURN hash_actual = crypt(pass, hash_actual);
    END IF;

    -- Clave antigua (MD5): si coincide, se migra a bcrypt en este momento.
    IF hash_actual = md5(pass || usuario || 'ok') THEN
        UPDATE admin_usuarios SET clave = crypt(pass, gen_salt('bf', 10)) WHERE nickname = usuario;
        RETURN TRUE;
    END IF;

    RETURN FALSE;
END
$BODY$
  LANGUAGE plpgsql;

-- Asigna o cambia la clave de un usuario (bcrypt). Uso:
--   SELECT establecerclave('darkps', 'NuevaClaveSegura2026');
CREATE OR REPLACE FUNCTION public.establecerclave(usuario character varying, nueva character varying)
  RETURNS boolean AS
$BODY$
BEGIN
    IF nueva IS NULL OR length(nueva) < 8 THEN
        RAISE EXCEPTION 'La clave debe tener al menos 8 caracteres';
    END IF;
    UPDATE admin_usuarios SET clave = crypt(nueva, gen_salt('bf', 10)) WHERE nickname = usuario;
    RETURN FOUND;
END
$BODY$
  LANGUAGE plpgsql;

-- ---------------------------------------------------------------------
-- 2. Movimientos de inventario
--    Las funciones editarstockinventario() y obtenermovimientos() se
--    actualizaron después del respaldo de abril de 2017 y usan columnas
--    (cantidad, fecha) que la tabla no tenía: fallaban al ejecutarse.
-- ---------------------------------------------------------------------
ALTER TABLE public.movimientos ADD COLUMN IF NOT EXISTS cantidad numeric(20,2);
ALTER TABLE public.movimientos ADD COLUMN IF NOT EXISTS fecha timestamp DEFAULT now();
ALTER TABLE public.movimientos ALTER COLUMN total DROP NOT NULL;
ALTER TABLE public.movimientos ALTER COLUMN "tipoMov" DROP NOT NULL;
ALTER TABLE public.movimientos ALTER COLUMN idcaja DROP NOT NULL;

-- El id es integer pero la función declaraba bigint: error "structure of query does not match".
DROP FUNCTION IF EXISTS public.obtenermovimientos();
CREATE OR REPLACE FUNCTION public.obtenermovimientos()
  RETURNS TABLE(codigo bigint, cantidad numeric(20,2), comenta varchar, fech timestamp, codinv int, est boolean) AS
$BODY$
BEGIN
    RETURN QUERY
        SELECT m.id::bigint, m.cantidad, m.comentario, m.fecha, m.idinventario, m.estado
        FROM movimientos AS m
        ORDER BY m.id;
END
$BODY$
  LANGUAGE plpgsql;
