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

-- ---------------------------------------------------------------------
-- 3. Columnas "estado" obligatorias sin valor por defecto
--    registrarcategoria() no envía estado y fallaba siempre ("null value in
--    column estado"). Lo mismo ocurriría con empleados, cajas e impuestos.
-- ---------------------------------------------------------------------
ALTER TABLE public.categorias ALTER COLUMN estado SET DEFAULT true;
ALTER TABLE public.empleados  ALTER COLUMN estado SET DEFAULT true;
ALTER TABLE public.cajas      ALTER COLUMN estado SET DEFAULT true;
ALTER TABLE public.impuestos  ALTER COLUMN estado SET DEFAULT true;

-- ---------------------------------------------------------------------
-- 4. Ventas: tipo de documento (Ticket / Factura / Crédito Fiscal)
--    La aplicación enviaba 11 parámetros a registrarventa() (el último, el tipo)
--    pero la base tenía 10, no existían la tabla ni obtenertiposventas() /
--    obtenertipoventa(), y obtenerventas() no devolvía la columna "tipo":
--    no se podía registrar ninguna venta ni abrir Consultas > Ventas.
--    Además ventas.observacion era obligatoria y la aplicación envía NULL
--    cuando no hay comentario.
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.tipoventas (
    id      integer PRIMARY KEY,
    nombre  varchar(40) NOT NULL UNIQUE,
    estado  boolean NOT NULL DEFAULT true
);
-- Mismo orden que el selector de la pantalla de ventas.
INSERT INTO public.tipoventas (id, nombre) VALUES (1, 'Ticket'), (2, 'Factura'), (3, 'Crédito Fiscal')
ON CONFLICT (id) DO NOTHING;

ALTER TABLE public.ventas ADD COLUMN IF NOT EXISTS idtipoventa integer REFERENCES public.tipoventas (id);
-- Ventas anteriores: con IVA desglosado eran crédito fiscal; el resto, ticket.
UPDATE public.ventas SET idtipoventa = CASE WHEN coalesce(iva, 0) > 0 THEN 3 ELSE 1 END WHERE idtipoventa IS NULL;
ALTER TABLE public.ventas ALTER COLUMN idtipoventa SET DEFAULT 1;
ALTER TABLE public.ventas ALTER COLUMN idtipoventa SET NOT NULL;
ALTER TABLE public.ventas ALTER COLUMN observacion DROP NOT NULL;

CREATE OR REPLACE FUNCTION public.obtenertiposventas() RETURNS TABLE (codigo int, tipo varchar) AS
$$ SELECT id, nombre FROM tipoventas WHERE estado ORDER BY id $$ LANGUAGE sql STABLE;

CREATE OR REPLACE FUNCTION public.obtenertipoventa(cod bigint) RETURNS TABLE (codigo int, tipo varchar) AS
$$ SELECT id, nombre FROM tipoventas WHERE id = cod $$ LANGUAGE sql STABLE;

CREATE OR REPLACE FUNCTION public.registrarventa(
    cliente int, empleado int, tot numeric, camb numeric, comentario text, ltr text, detalles json,
    subtot numeric, iva numeric, nfact varchar, tipo bigint)
  RETURNS void AS
$BODY$
DECLARE
    codventa bigint;
BEGIN
    IF json_array_length(detalles) = 0 THEN
        RAISE EXCEPTION 'La venta no tiene productos';
    END IF;
    INSERT INTO ventas (fecha, total, cambio, observacion, letra, idempleado, idcliente, subtotal, iva, nfactura, idtipoventa)
    VALUES (now(), tot, camb, comentario, ltr, empleado, cliente, subtot, iva, nfact, tipo)
    RETURNING id INTO codventa;

    INSERT INTO detalleventas (idventa, idinventario, cantidad, idunidad, preciounitario, importe, descporcentaje)
    SELECT codventa, tbl.idinv, tbl.cant, tbl.unidad, tbl.precio, tbl.imp, tbl.descpor
    FROM json_to_recordset(detalles) AS tbl(idinv int, cant numeric, unidad int, precio numeric, imp numeric, descpor numeric);

    UPDATE inventario i SET stock = i.stock - tbl.cant
    FROM json_to_recordset(detalles) AS tbl(idinv int, cant numeric)
    WHERE i.id = tbl.idinv;
END
$BODY$
  LANGUAGE plpgsql;

DROP FUNCTION IF EXISTS public.obtenerventas();
CREATE OR REPLACE FUNCTION public.obtenerventas() RETURNS TABLE (
    cod bigint, cliente int, empleado int, tot numeric, camb numeric, comentario text, ltr text,
    subtot numeric, iva numeric, nfact varchar, fecha timestamp, estado boolean, tipo int) AS
$$
    SELECT v.id, v.idcliente, v.idempleado, v.total, v.cambio, v.observacion, v.letra, v.subtotal, v.iva,
           v.nfactura, v.fecha, v.estado, v.idtipoventa
    FROM ventas AS v
    ORDER BY v.fecha DESC
$$ LANGUAGE sql STABLE;

-- ---------------------------------------------------------------------
-- 5. Menús y permisos sincronizados con el menú actual de la aplicación
--    La aplicación habilita cada opción comparando su texto con admin_menus.
--    Esa tabla quedó como en abril de 2017: varias opciones (Caja, Ajuste de
--    Inventario, Movimientos, Categorías, etc.) no existían y quedaban
--    deshabilitadas incluso para el administrador.
-- ---------------------------------------------------------------------
UPDATE public.admin_modulos SET nombre = 'Configuración' WHERE nombre = 'Sistema';

-- Renombres de entradas antiguas cuyo texto cambió en el menú.
UPDATE public.admin_menus m SET nombre = r.nuevo
FROM (VALUES ('Operaciones', 'Corte de Caja', 'Caja'),
             ('Procesos', 'Importar de Excel', 'Importar desde Excel'),
             ('Configuración', 'Empresa', 'Datos de Empresa'),
             ('Configuración', 'Impresora', 'Configurar Impresora')) AS r(modulo, viejo, nuevo)
JOIN public.admin_modulos mo ON mo.nombre = r.modulo
WHERE m.idmodulo = mo.id AND m.nombre = r.viejo;

CREATE TEMP TABLE tmp_menu_actual (modulo varchar, nombre varchar, orden int);
INSERT INTO tmp_menu_actual VALUES
  ('Operaciones', 'Clientes', 1), ('Operaciones', 'Proveedores', 2), ('Operaciones', 'Articulos', 3),
  ('Operaciones', 'Compras', 4), ('Operaciones', 'Ventas', 5), ('Operaciones', 'Inventario Inicial', 6),
  ('Operaciones', 'Caja', 7),
  ('Consultas', 'Compras', 1), ('Consultas', 'Ventas', 2), ('Consultas', 'Ajuste de Inventario', 3),
  ('Consultas', 'Corte de Caja', 4), ('Consultas', 'Movimientos', 5),
  ('Procesos', 'Actualizacion de Precios', 1), ('Procesos', 'Exportar a Excel', 2),
  ('Procesos', 'Importar desde Excel', 3), ('Procesos', 'Ajustar Categorias', 4),
  ('Reportes', 'Compras', 1), ('Reportes', 'Ventas', 2), ('Reportes', 'Movimientos', 3),
  ('Reportes', 'Cortes de Caja', 4), ('Reportes', 'Bodegas y Costos', 5), ('Reportes', 'Lista de Precios', 6),
  ('Reportes', 'Clientes', 7), ('Reportes', 'Proveedores', 8),
  ('Configuración', 'Administrar', 1), ('Configuración', 'Usuarios', 2), ('Configuración', 'Roles', 3),
  ('Configuración', 'Datos de Empresa', 4), ('Configuración', 'Configurar Impresora', 5),
  ('Configuración', 'Unidades', 6), ('Configuración', 'Categorias', 7);

INSERT INTO public.admin_menus (nombre, idmodulo)
SELECT t.nombre, mo.id
FROM tmp_menu_actual t JOIN public.admin_modulos mo ON mo.nombre = t.modulo
WHERE NOT EXISTS (SELECT 1 FROM public.admin_menus m WHERE m.idmodulo = mo.id AND lower(m.nombre) = lower(t.nombre))
ORDER BY mo.id, t.orden;

-- Entradas antiguas que ya no existen en el menú (Respaldos, Farmacias, Operatividad, ...).
DELETE FROM public.admin_permisos p USING public.admin_menus m, public.admin_modulos mo
WHERE p.idmenu = m.id AND mo.id = m.idmodulo
  AND NOT EXISTS (SELECT 1 FROM tmp_menu_actual t WHERE t.modulo = mo.nombre AND lower(t.nombre) = lower(m.nombre));
DELETE FROM public.admin_menus m USING public.admin_modulos mo
WHERE mo.id = m.idmodulo
  AND NOT EXISTS (SELECT 1 FROM tmp_menu_actual t WHERE t.modulo = mo.nombre AND lower(t.nombre) = lower(m.nombre))
  AND NOT EXISTS (SELECT 1 FROM public.admin_menus h WHERE h.idmenu = m.id);

-- Cada rol recibe una fila de permiso por cada opción nueva: habilitada para el
-- rol Administrador, deshabilitada para los demás (se ajusta en Configuración > Roles).
INSERT INTO public.admin_permisos (idnivel, idmenu, permiso)
SELECT n.id, m.id, lower(n.nombre) = 'administrador'
FROM public.admin_niveles n CROSS JOIN public.admin_menus m
WHERE NOT EXISTS (SELECT 1 FROM public.admin_permisos p WHERE p.idnivel = n.id AND p.idmenu = m.id);

DROP TABLE tmp_menu_actual;

-- obtenermenus(): en el orden del menú, para el editor de roles.
CREATE OR REPLACE FUNCTION public.obtenermenus() RETURNS TABLE (codigo int, menu varchar) AS
$$ SELECT m.id, m.nombre FROM admin_menus AS m ORDER BY m.idmodulo, m.id $$ LANGUAGE sql STABLE;

-- Versión antigua de 10 parámetros, reemplazada por la de 11 (con tipo de venta).
DROP FUNCTION IF EXISTS public.registrarventa(int, int, numeric, numeric, text, text, json, numeric, numeric, varchar);

-- ---------------------------------------------------------------------
-- 6. Secuencias sincronizadas con los datos
--    En el respaldo de 2017 algunas secuencias (categorías, empleados) quedaron
--    por detrás del id máximo: el siguiente registro fallaba con "duplicate key".
-- ---------------------------------------------------------------------
DO $$
DECLARE
    r record;
    maximo bigint;
BEGIN
    FOR r IN SELECT table_name AS tabla, column_name AS col,
                    substring(column_default FROM 'nextval\(''([^'']+)''') AS seq
             FROM information_schema.columns
             WHERE table_schema = 'public' AND column_default LIKE 'nextval(%'
    LOOP
        EXECUTE format('SELECT coalesce(max(%I), 0) FROM public.%I', r.col, r.tabla) INTO maximo;
        PERFORM setval(r.seq, greatest(maximo, 1), maximo > 0);
    END LOOP;
END $$;
