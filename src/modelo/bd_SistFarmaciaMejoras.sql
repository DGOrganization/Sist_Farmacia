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

-- registrarventa(): definida en la sección 7 (ventas ligadas al turno de caja).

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
  ('Consultas', 'Corte de Caja', 4), ('Consultas', 'Movimientos', 5), ('Consultas', 'Alertas de Inventario', 6),
  ('Procesos', 'Actualizacion de Precios', 1), ('Procesos', 'Exportar a Excel', 2),
  ('Procesos', 'Importar desde Excel', 3), ('Procesos', 'Ajustar Categorias', 4),
  ('Procesos', 'Traslado entre Bodegas', 5),
  ('Reportes', 'Compras', 1), ('Reportes', 'Ventas', 2), ('Reportes', 'Movimientos', 3),
  ('Reportes', 'Cortes de Caja', 4), ('Reportes', 'Bodegas y Costos', 5), ('Reportes', 'Lista de Precios', 6),
  ('Reportes', 'Clientes', 7), ('Reportes', 'Proveedores', 8),
  ('Configuración', 'Administrar', 1), ('Configuración', 'Usuarios', 2), ('Configuración', 'Roles', 3),
  ('Configuración', 'Datos de Empresa', 4), ('Configuración', 'Configurar Impresora', 5),
  ('Configuración', 'Unidades', 6), ('Configuración', 'Categorias', 7), ('Configuración', 'Bodegas', 8),
  ('Configuración', 'Respaldo de Datos', 9), ('Configuración', 'Base de Datos', 10);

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

-- Versión antigua de 10 parámetros, reemplazada en la sección 7.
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

-- ---------------------------------------------------------------------
-- 7. Caja: apertura, ventas por turno, entradas/salidas, devoluciones y cierre
--    Las tablas cajas, cortecajas y resumencortecaja existían desde 2017 pero
--    ninguna pantalla las usaba. Cada fila de cortecajas es ahora un turno:
--    se abre con un fondo inicial y se cierra contando el efectivo.
-- ---------------------------------------------------------------------
INSERT INTO public.cajas (nombre, total)
SELECT 'Caja 1', 0 WHERE NOT EXISTS (SELECT 1 FROM public.cajas);

ALTER TABLE public.cortecajas ADD COLUMN IF NOT EXISTS apertura timestamp NOT NULL DEFAULT now();
ALTER TABLE public.cortecajas ADD COLUMN IF NOT EXISTS fondo numeric(20,2) NOT NULL DEFAULT 0;
ALTER TABLE public.cortecajas ADD COLUMN IF NOT EXISTS idempleado integer REFERENCES public.empleados (id);
ALTER TABLE public.cortecajas ADD COLUMN IF NOT EXISTS idempleadocierre integer REFERENCES public.empleados (id);
ALTER TABLE public.cortecajas ADD COLUMN IF NOT EXISTS cerrado boolean NOT NULL DEFAULT false;
ALTER TABLE public.cortecajas ADD COLUMN IF NOT EXISTS observacion text;
-- Mientras el turno está abierto aún no hay fecha de cierre ni conteo.
ALTER TABLE public.cortecajas ALTER COLUMN fecha DROP NOT NULL;
ALTER TABLE public.cortecajas ALTER COLUMN contado DROP NOT NULL;
ALTER TABLE public.cortecajas ALTER COLUMN calculado DROP NOT NULL;
ALTER TABLE public.cortecajas ALTER COLUMN diferencia DROP NOT NULL;
ALTER TABLE public.cortecajas ALTER COLUMN retiro DROP NOT NULL;
-- Un solo turno abierto por caja.
CREATE UNIQUE INDEX IF NOT EXISTS cortecajas_un_turno_abierto ON public.cortecajas (idcaja) WHERE NOT cerrado;

ALTER TABLE public.resumencortecaja ADD COLUMN IF NOT EXISTS devoluciones numeric(20,2) NOT NULL DEFAULT 0;
ALTER TABLE public.resumencortecaja ADD COLUMN IF NOT EXISTS ganancia numeric(20,2) NOT NULL DEFAULT 0;

CREATE TABLE IF NOT EXISTS public.movimientoscaja (
    id          serial PRIMARY KEY,
    idcorte     integer NOT NULL REFERENCES public.cortecajas (id),
    tipo        char(1) NOT NULL CHECK (tipo IN ('E', 'S')),
    monto       numeric(20,2) NOT NULL CHECK (monto > 0),
    concepto    varchar(255) NOT NULL,
    fecha       timestamp NOT NULL DEFAULT now(),
    idempleado  integer REFERENCES public.empleados (id)
);

ALTER TABLE public.ventas ADD COLUMN IF NOT EXISTS idcorte integer REFERENCES public.cortecajas (id);
ALTER TABLE public.ventas ADD COLUMN IF NOT EXISTS idcorteanulacion integer REFERENCES public.cortecajas (id);
ALTER TABLE public.ventas ADD COLUMN IF NOT EXISTS fechaanulacion timestamp;

-- Turno abierto de una caja (o el más reciente de cualquiera si caja es NULL).
CREATE OR REPLACE FUNCTION public.turnoabierto(caja int) RETURNS int AS
$$ SELECT id FROM cortecajas WHERE NOT cerrado AND (caja IS NULL OR idcaja = caja) ORDER BY apertura DESC LIMIT 1 $$
LANGUAGE sql STABLE;

CREATE OR REPLACE FUNCTION public.obtenercajas() RETURNS TABLE (codigo int, nombre varchar) AS
$$ SELECT id, nombre FROM cajas WHERE estado ORDER BY id $$ LANGUAGE sql STABLE;

DROP FUNCTION IF EXISTS public.obtenerturnoabierto(int);
CREATE OR REPLACE FUNCTION public.obtenerturnoabierto(caja int) RETURNS TABLE (
    cod int, codcaja int, nomcaja varchar, codempleado int, empleado text, apertura timestamp, fondo numeric) AS
$$
    SELECT c.id, c.idcaja, k.nombre, c.idempleado,
           trim(p.nombre || ' ' || p.apellidopaterno || ' ' || coalesce(p.apellidomaterno, '')), c.apertura, c.fondo
    FROM cortecajas c
    JOIN cajas k ON k.id = c.idcaja
    LEFT JOIN empleados e ON e.id = c.idempleado
    LEFT JOIN personas p ON p.id = e.idpersona
    WHERE c.id = turnoabierto(caja)
$$ LANGUAGE sql STABLE;

CREATE OR REPLACE FUNCTION public.abrircaja(caja int, empleado int, fondoinicial numeric) RETURNS int AS
$BODY$
DECLARE
    turno int;
BEGIN
    IF fondoinicial IS NULL OR fondoinicial < 0 THEN
        RAISE EXCEPTION 'El fondo inicial no puede ser negativo';
    END IF;
    IF turnoabierto(caja) IS NOT NULL THEN
        RAISE EXCEPTION 'La caja ya está abierta';
    END IF;
    INSERT INTO cortecajas (idcaja, idempleado, apertura, fondo)
    VALUES (caja, empleado, now(), fondoinicial)
    RETURNING id INTO turno;
    RETURN turno;
END
$BODY$ LANGUAGE plpgsql;

-- Resumen de uno o varios turnos. El efectivo esperado es:
-- fondo + ventas - devoluciones + entradas - salidas.
-- La ganancia usa como costo el último precio de compra de cada producto.
DROP FUNCTION IF EXISTS public.resumencaja(int[]);
CREATE OR REPLACE FUNCTION public.resumencaja(turnos int[]) RETURNS TABLE (
    fondo numeric, ventas numeric, nventas int, devoluciones numeric, entradas numeric, salidas numeric,
    esperado numeric, ganancia numeric) AS
$$
    WITH f AS (SELECT coalesce(sum(c.fondo), 0) AS v FROM cortecajas c WHERE c.id = ANY(turnos)),
         v AS (SELECT coalesce(sum(x.total), 0) AS v, count(*)::int AS n FROM ventas x WHERE x.idcorte = ANY(turnos)),
         d AS (SELECT coalesce(sum(x.total), 0) AS v FROM ventas x WHERE x.idcorteanulacion = ANY(turnos)),
         m AS (SELECT coalesce(sum(monto) FILTER (WHERE tipo = 'E'), 0) AS e,
                      coalesce(sum(monto) FILTER (WHERE tipo = 'S'), 0) AS s
               FROM movimientoscaja WHERE idcorte = ANY(turnos)),
         g AS (SELECT round(coalesce(sum(dv.importe - dv.cantidad * coalesce(costo.precio, 0)), 0), 2) AS v
               FROM ventas x
               JOIN detalleventas dv ON dv.idventa = x.id
               LEFT JOIN LATERAL (
                   SELECT dc.preciounitario AS precio
                   FROM detallecompras dc JOIN compras co ON co.id = dc.idcompra
                   WHERE dc.idinventario = dv.idinventario AND co.estado IS NOT FALSE
                   ORDER BY co.fecha DESC LIMIT 1) costo ON true
               WHERE x.idcorte = ANY(turnos) AND x.estado)
    SELECT f.v, v.v, v.n, d.v, m.e, m.s, f.v + v.v - d.v + m.e - m.s, g.v
    FROM f, v, d, m, g
$$ LANGUAGE sql STABLE;

-- Turnos de una caja abiertos en un día (corte del día).
CREATE OR REPLACE FUNCTION public.turnosdia(caja int, dia date) RETURNS int[] AS
$$ SELECT coalesce(array_agg(id ORDER BY id), '{}') FROM cortecajas WHERE idcaja = caja AND apertura::date = dia $$
LANGUAGE sql STABLE;

DROP FUNCTION IF EXISTS public.obtenermovimientoscaja(int[]);
CREATE OR REPLACE FUNCTION public.obtenermovimientoscaja(turnos int[]) RETURNS TABLE (
    cod int, tipo char, monto numeric, concepto varchar, fecha timestamp) AS
$$ SELECT id, tipo, monto, concepto, fecha FROM movimientoscaja WHERE idcorte = ANY(turnos) ORDER BY fecha $$
LANGUAGE sql STABLE;

CREATE OR REPLACE FUNCTION public.registrarmovimientocaja(caja int, empleado int, tip char, mon numeric, concep varchar)
RETURNS int AS
$BODY$
DECLARE
    turno int;
    codigo int;
BEGIN
    turno := turnoabierto(caja);
    IF turno IS NULL THEN
        RAISE EXCEPTION 'La caja está cerrada: ábrala en Operaciones > Caja';
    END IF;
    IF mon IS NULL OR mon <= 0 THEN
        RAISE EXCEPTION 'El monto debe ser mayor que cero';
    END IF;
    IF coalesce(btrim(concep), '') = '' THEN
        RAISE EXCEPTION 'Indique el concepto del movimiento';
    END IF;
    IF tip = 'S' AND mon > (SELECT r.esperado FROM resumencaja(ARRAY[turno]) r) THEN
        RAISE EXCEPTION 'No hay suficiente efectivo en caja para esa salida';
    END IF;
    INSERT INTO movimientoscaja (idcorte, tipo, monto, concepto, idempleado)
    VALUES (turno, tip, mon, btrim(concep), empleado)
    RETURNING id INTO codigo;
    RETURN codigo;
END
$BODY$ LANGUAGE plpgsql;

DROP FUNCTION IF EXISTS public.cerrarcaja(int, int, numeric, text);
CREATE OR REPLACE FUNCTION public.cerrarcaja(turno int, empleado int, efectivo numeric, comentario text)
RETURNS TABLE (calculado numeric, diferencia numeric) AS
$BODY$
DECLARE
    r record;
BEGIN
    IF NOT EXISTS (SELECT 1 FROM cortecajas WHERE id = turno AND NOT cerrado) THEN
        RAISE EXCEPTION 'El turno ya está cerrado';
    END IF;
    IF efectivo IS NULL OR efectivo < 0 THEN
        RAISE EXCEPTION 'Indique el efectivo contado en caja';
    END IF;
    SELECT * INTO r FROM resumencaja(ARRAY[turno]);
    UPDATE cortecajas c
    SET fecha = now(), contado = efectivo, calculado = r.esperado, diferencia = efectivo - r.esperado,
        retiro = efectivo, cerrado = true, idempleadocierre = empleado, observacion = comentario
    WHERE c.id = turno;
    INSERT INTO resumencortecaja (ventcontado, comcontado, entramovi, salicompra, salimovi, idcorte, devoluciones, ganancia)
    VALUES (r.ventas, 0, r.entradas, 0, r.salidas, turno, r.devoluciones, r.ganancia);
    RETURN QUERY SELECT r.esperado, efectivo - r.esperado;
END
$BODY$ LANGUAGE plpgsql;

-- registrarventa(): definida en la sección 8 (consumidor final y numeración de documentos).

-- Anular una venta: antes solo cambiaba el estado, sin devolver los productos
-- al inventario. Ahora los devuelve y registra la devolución del efectivo en el
-- turno abierto (la caja debe estar abierta para entregar el dinero).
CREATE OR REPLACE FUNCTION public.anularventas(cod bigint) RETURNS void AS
$BODY$
DECLARE
    vigente boolean;
    cajaventa int;
    turno int;
BEGIN
    SELECT v.estado, c.idcaja INTO vigente, cajaventa
    FROM ventas v LEFT JOIN cortecajas c ON c.id = v.idcorte
    WHERE v.id = cod FOR UPDATE OF v;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'La venta no existe';
    END IF;
    IF vigente IS FALSE THEN
        RAISE EXCEPTION 'La venta ya está anulada';
    END IF;
    turno := coalesce(turnoabierto(cajaventa), turnoabierto(NULL));
    IF turno IS NULL THEN
        RAISE EXCEPTION 'La caja está cerrada: ábrala para devolver el efectivo de la venta';
    END IF;
    UPDATE ventas SET estado = false, idcorteanulacion = turno, fechaanulacion = now() WHERE id = cod;
    UPDATE inventario i SET stock = i.stock + d.cant
    FROM (SELECT idinventario, sum(cantidad) AS cant FROM detalleventas WHERE idventa = cod GROUP BY idinventario) d
    WHERE i.id = d.idinventario;
END
$BODY$ LANGUAGE plpgsql;

-- ---------------------------------------------------------------------
-- 8. Consumidor final, datos para Crédito Fiscal y numeración
--    Antes toda venta exigía elegir un cliente. Ahora el Ticket y la Factura
--    se pueden emitir a "Consumidor final" (sin cliente); el Crédito Fiscal
--    exige un cliente con NRC, NIT y giro, que se guardan en el cliente.
--    El número de documento se sugiere (último + 1) y no puede repetirse
--    dentro del mismo tipo; el ticket se numera solo si se deja vacío.
-- ---------------------------------------------------------------------
ALTER TABLE public.clientes ADD COLUMN IF NOT EXISTS nrc varchar(20);
ALTER TABLE public.clientes ADD COLUMN IF NOT EXISTS giro varchar(150);

CREATE OR REPLACE FUNCTION public.obtenerdatosfiscales(cliente int)
  RETURNS TABLE (nrc varchar, nit varchar, giro varchar) AS
$$
    SELECT c.nrc, nullif(btrim(p.nit), '')::varchar, c.giro
    FROM clientes c JOIN personas p ON p.id = c.idpersona
    WHERE c.id = cliente
$$ LANGUAGE sql STABLE;

CREATE OR REPLACE FUNCTION public.guardardatosfiscales(cliente int, pnrc varchar, pnit varchar, pgiro varchar)
  RETURNS void AS
$BODY$
BEGIN
    IF nullif(btrim(pnrc), '') IS NULL THEN
        RAISE EXCEPTION 'Escriba el NRC del cliente';
    END IF;
    IF nullif(btrim(pnit), '') IS NULL THEN
        RAISE EXCEPTION 'Escriba el NIT del cliente';
    END IF;
    IF nullif(btrim(pgiro), '') IS NULL THEN
        RAISE EXCEPTION 'Escriba el giro o actividad económica del cliente';
    END IF;
    IF length(btrim(pnit)) > 17 THEN
        RAISE EXCEPTION 'El NIT no puede tener más de 17 caracteres';
    END IF;
    UPDATE clientes SET nrc = btrim(pnrc), giro = btrim(pgiro) WHERE id = cliente;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'El cliente no existe';
    END IF;
    UPDATE personas p SET nit = btrim(pnit) FROM clientes c WHERE c.id = cliente AND p.id = c.idpersona;
END
$BODY$ LANGUAGE plpgsql;

-- Siguiente número sugerido para un tipo de documento (solo cuenta números enteros).
CREATE OR REPLACE FUNCTION public.siguientenumerodocumento(tipo bigint) RETURNS varchar AS
$$
    SELECT (coalesce(max(btrim(nfactura)::bigint), 0) + 1)::varchar
    FROM ventas
    WHERE idtipoventa = tipo AND btrim(nfactura) ~ '^[0-9]{1,18}$'
$$ LANGUAGE sql STABLE;

DROP FUNCTION IF EXISTS public.registrarventa(int, int, numeric, numeric, text, text, json, numeric, numeric, varchar, bigint);
DROP FUNCTION IF EXISTS public.registrarventa(int, int, numeric, numeric, text, text, json, numeric, numeric, varchar, bigint, int);
CREATE OR REPLACE FUNCTION public.registrarventa(
    cliente int, empleado int, tot numeric, camb numeric, comentario text, ltr text, detalles json,
    subtot numeric, iva numeric, nfact varchar, tipo bigint, caja int DEFAULT NULL)
  RETURNS bigint AS
$BODY$
DECLARE
    codventa bigint;
    turno int;
    codcliente int := nullif(cliente, 0);
    numero varchar := nullif(btrim(nfact), '');
    nombretipo varchar;
    falta record;
BEGIN
    IF detalles IS NULL OR json_array_length(detalles) = 0 THEN
        RAISE EXCEPTION 'La venta no tiene productos';
    END IF;
    IF EXISTS (SELECT 1 FROM json_to_recordset(detalles) AS t(cant numeric) WHERE t.cant IS NULL OR t.cant <= 0) THEN
        RAISE EXCEPTION 'Las cantidades a vender deben ser mayores que cero';
    END IF;
    -- Existencias: se bloquean las filas del inventario (dos cajas no venden la misma última unidad)
    -- y se compara lo pedido, sumado por producto, con lo que hay.
    PERFORM 1 FROM inventario i
    WHERE i.id IN (SELECT t.idinv FROM json_to_recordset(detalles) AS t(idinv int))
    ORDER BY i.id FOR UPDATE;
    SELECT a.nombre, i.stock, p.cant INTO falta
    FROM (SELECT t.idinv, sum(t.cant) AS cant FROM json_to_recordset(detalles) AS t(idinv int, cant numeric)
          GROUP BY t.idinv) p
    JOIN inventario i ON i.id = p.idinv
    JOIN articulos a ON a.id = i.idarticulo
    WHERE p.cant > i.stock
    ORDER BY a.nombre
    LIMIT 1;
    IF FOUND THEN
        RAISE EXCEPTION 'No hay suficiente existencia de %: hay %, se quieren vender %',
            falta.nombre, greatest(falta.stock, 0), falta.cant;
    END IF;
    SELECT nombre INTO nombretipo FROM tipoventas WHERE id = tipo;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'Tipo de documento no válido';
    END IF;
    turno := turnoabierto(caja);
    IF turno IS NULL THEN
        RAISE EXCEPTION 'La caja está cerrada: ábrala en Operaciones > Caja antes de vender';
    END IF;
    IF tipo = 3 AND NOT EXISTS (
            SELECT 1 FROM obtenerdatosfiscales(codcliente) d
            WHERE nullif(btrim(d.nrc), '') IS NOT NULL AND d.nit IS NOT NULL AND nullif(btrim(d.giro), '') IS NOT NULL) THEN
        RAISE EXCEPTION 'El Crédito Fiscal requiere un cliente con NRC, NIT y giro';
    END IF;
    -- Serializa la numeración para que dos cajas no tomen el mismo número.
    PERFORM pg_advisory_xact_lock(7311, tipo::int);
    IF numero IS NULL THEN
        IF tipo <> 1 THEN
            RAISE EXCEPTION 'Escriba el número de % del talonario', nombretipo;
        END IF;
        numero := siguientenumerodocumento(tipo);
    END IF;
    IF EXISTS (SELECT 1 FROM ventas v WHERE v.idtipoventa = tipo AND btrim(v.nfactura) = numero) THEN
        RAISE EXCEPTION 'Ya existe un documento % con el número %', nombretipo, numero;
    END IF;
    INSERT INTO ventas (fecha, total, cambio, observacion, letra, idempleado, idcliente, subtotal, iva, nfactura,
                        idtipoventa, idcorte)
    VALUES (now(), tot, camb, comentario, ltr, empleado, codcliente, subtot, iva, numero, tipo, turno)
    RETURNING id INTO codventa;

    INSERT INTO detalleventas (idventa, idinventario, cantidad, idunidad, preciounitario, importe, descporcentaje)
    SELECT codventa, tbl.idinv, tbl.cant, tbl.unidad, tbl.precio, tbl.imp, tbl.descpor
    FROM json_to_recordset(detalles) AS tbl(idinv int, cant numeric, unidad int, precio numeric, imp numeric, descpor numeric);

    UPDATE inventario i SET stock = i.stock - tbl.cant
    FROM json_to_recordset(detalles) AS tbl(idinv int, cant numeric)
    WHERE i.id = tbl.idinv;
    RETURN codventa;
END
$BODY$
  LANGUAGE plpgsql;

-- Número de documento asignado a una venta (el ticket se numera en la base).
CREATE OR REPLACE FUNCTION public.numerodocumento(cod bigint) RETURNS varchar AS
$$ SELECT nfactura FROM ventas WHERE id = cod $$ LANGUAGE sql STABLE;

-- ---------------------------------------------------------------------
-- 9. Usuarios
--    Configuración > Usuarios no guardaba, editaba ni borraba: no existían
--    las funciones. Cada usuario es un empleado (datos personales con su
--    distrito) con acceso al sistema (usuario, clave bcrypt, rol y estado).
--    Siempre debe quedar al menos un Administrador activo.
-- ---------------------------------------------------------------------
CREATE OR REPLACE FUNCTION public.obtenerlistausuarios()
  RETURNS TABLE (nickname varchar, empleado text, rol varchar, estado boolean) AS
$$
    SELECT u.nickname, concat_ws(' ', p.nombre, p.apellidopaterno, nullif(p.apellidomaterno, '')),
           n.nombre, coalesce(u.estado, false)
    FROM admin_usuarios u
    LEFT JOIN empleados e ON e.id = u.idempleado
    LEFT JOIN personas p ON p.id = e.idpersona
    LEFT JOIN admin_niveles n ON n.id = u.idnivel
    ORDER BY lower(u.nickname)
$$ LANGUAGE sql STABLE;

CREATE OR REPLACE FUNCTION public.obtenerdatosusuario(usuario varchar)
  RETURNS TABLE (nickname varchar, estado boolean, nivel int, empleado int, nombre varchar, apellido1 varchar,
                 apellido2 varchar, dui varchar, nit varchar, sexo varchar, nacimiento date, direccion text,
                 email varchar, distrito int, telefono varchar) AS
-- plpgsql (no sql): personas.iddistrito la crea bd_SistFarmaciaDistritos.sql, que se instala después.
$$
#variable_conflict use_column
BEGIN
    RETURN QUERY
    SELECT u.nickname, coalesce(u.estado, false), u.idnivel, u.idempleado, p.nombre, p.apellidopaterno,
           p.apellidomaterno, btrim(p.dui)::varchar, btrim(p.nit)::varchar, p.sexo::varchar, p.fechanacimiento,
           p.direccion, p.email, p.iddistrito,
           (SELECT t.numero FROM telefonos t WHERE t.idpersona = p.id AND t.estado ORDER BY t.id LIMIT 1)
    FROM admin_usuarios u
    LEFT JOIN empleados e ON e.id = u.idempleado
    LEFT JOIN personas p ON p.id = e.idpersona
    WHERE u.nickname = usuario;
END
$$ LANGUAGE plpgsql STABLE;

-- Falla si no queda ningún Administrador activo (se llama al final de cada cambio).
CREATE OR REPLACE FUNCTION public.validaradministradores() RETURNS void AS
$BODY$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM admin_usuarios u JOIN admin_niveles n ON n.id = u.idnivel
                   WHERE u.estado AND lower(n.nombre) = 'administrador') THEN
        RAISE EXCEPTION 'Debe quedar al menos un usuario Administrador activo';
    END IF;
END
$BODY$ LANGUAGE plpgsql;

CREATE OR REPLACE FUNCTION public.guardarusuario(
    nuevo boolean, usuario varchar, clave varchar, nivel int, activo boolean,
    pnombre varchar, papellido1 varchar, papellido2 varchar, pdui varchar, pnit varchar, psexo varchar,
    pnacimiento date, pdireccion text, pemail varchar, pdistrito int, ptelefono varchar)
  RETURNS void AS
$BODY$
DECLARE
    codempleado int;
    codpersona int;
    codtel int;
    usu varchar := btrim(usuario);
    tel varchar := nullif(btrim(ptelefono), '');
BEGIN
    IF usu IS NULL OR usu !~ '^[A-Za-z0-9._-]{3,20}$' THEN
        RAISE EXCEPTION 'El usuario debe tener de 3 a 20 letras o números, sin espacios (se permiten . - _)';
    END IF;
    IF nullif(btrim(pnombre), '') IS NULL OR nullif(btrim(papellido1), '') IS NULL THEN
        RAISE EXCEPTION 'Escriba el nombre y al menos un apellido';
    END IF;
    IF pdistrito IS NULL OR NOT EXISTS (SELECT 1 FROM distritos WHERE id = pdistrito) THEN
        RAISE EXCEPTION 'Elija el departamento, municipio y distrito del empleado';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM admin_niveles WHERE id = nivel) THEN
        RAISE EXCEPTION 'Elija el rol del usuario';
    END IF;
    IF upper(coalesce(psexo, '')) NOT IN ('M', 'F') THEN
        RAISE EXCEPTION 'Elija el sexo del empleado';
    END IF;

    IF nuevo THEN
        IF EXISTS (SELECT 1 FROM admin_usuarios WHERE lower(nickname) = lower(usu)) THEN
            RAISE EXCEPTION 'Ya existe el usuario %', usu;
        END IF;
        IF clave IS NULL OR length(clave) < 8 THEN
            RAISE EXCEPTION 'La clave debe tener al menos 8 caracteres';
        END IF;
        INSERT INTO personas (nombre, apellidopaterno, apellidomaterno, dui, nit, sexo, fechanacimiento, direccion,
                              email, iddistrito)
        VALUES (btrim(pnombre), btrim(papellido1), coalesce(btrim(papellido2), ''), nullif(btrim(pdui), ''),
                nullif(btrim(pnit), ''), upper(psexo), pnacimiento, coalesce(btrim(pdireccion), ''),
                nullif(btrim(pemail), ''), pdistrito)
        RETURNING id INTO codpersona;
        INSERT INTO empleados (idpersona, estado) VALUES (codpersona, activo) RETURNING id INTO codempleado;
        INSERT INTO admin_usuarios (nickname, clave, estado, idempleado, idnivel)
        VALUES (usu, crypt(clave, gen_salt('bf', 10)), activo, codempleado, nivel);
        IF tel IS NOT NULL THEN
            INSERT INTO telefonos (numero, tipo, idpersona) VALUES (tel, 'Celular', codpersona);
        END IF;
    ELSE
        SELECT u.idempleado, e.idpersona INTO codempleado, codpersona
        FROM admin_usuarios u LEFT JOIN empleados e ON e.id = u.idempleado
        WHERE u.nickname = usu;
        IF NOT FOUND THEN
            RAISE EXCEPTION 'El usuario % no existe', usu;
        END IF;
        IF nullif(clave, '') IS NOT NULL THEN
            PERFORM establecerclave(usu, clave);
        END IF;
        UPDATE admin_usuarios SET estado = activo, idnivel = nivel WHERE nickname = usu;
        IF codpersona IS NULL THEN
            -- Usuario antiguo sin empleado: se le crea uno.
            INSERT INTO personas (nombre, apellidopaterno, apellidomaterno, sexo, direccion, iddistrito)
            VALUES (btrim(pnombre), btrim(papellido1), '', upper(psexo), '', pdistrito) RETURNING id INTO codpersona;
            INSERT INTO empleados (idpersona) VALUES (codpersona) RETURNING id INTO codempleado;
            UPDATE admin_usuarios SET idempleado = codempleado WHERE nickname = usu;
        END IF;
        UPDATE personas SET nombre = btrim(pnombre), apellidopaterno = btrim(papellido1),
               apellidomaterno = coalesce(btrim(papellido2), ''), dui = nullif(btrim(pdui), ''),
               nit = nullif(btrim(pnit), ''), sexo = upper(psexo), fechanacimiento = pnacimiento,
               direccion = coalesce(btrim(pdireccion), ''), email = nullif(btrim(pemail), ''), iddistrito = pdistrito
        WHERE id = codpersona;
        UPDATE empleados SET estado = activo WHERE id = codempleado;
        SELECT id INTO codtel FROM telefonos WHERE idpersona = codpersona AND estado ORDER BY id LIMIT 1;
        IF tel IS NULL THEN
            UPDATE telefonos SET estado = false WHERE idpersona = codpersona;
        ELSIF codtel IS NULL THEN
            INSERT INTO telefonos (numero, tipo, idpersona) VALUES (tel, 'Celular', codpersona);
        ELSE
            UPDATE telefonos SET numero = tel WHERE id = codtel;
        END IF;
    END IF;
    PERFORM validaradministradores();
END
$BODY$ LANGUAGE plpgsql;

-- Borra el acceso de un usuario; el empleado se conserva (inactivo) porque sus
-- ventas, compras y cortes lo siguen referenciando.
CREATE OR REPLACE FUNCTION public.eliminarusuario(usuario varchar, actual varchar) RETURNS void AS
$BODY$
DECLARE
    codempleado int;
BEGIN
    IF usuario = actual THEN
        RAISE EXCEPTION 'No puede borrar el usuario con el que inició sesión';
    END IF;
    DELETE FROM admin_usuarios WHERE nickname = usuario RETURNING idempleado INTO codempleado;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'El usuario % no existe', usuario;
    END IF;
    UPDATE empleados SET estado = false WHERE id = codempleado;
    PERFORM validaradministradores();
END
$BODY$ LANGUAGE plpgsql;

-- ---------------------------------------------------------------------
-- 10. Inventario: ajustes, conteo físico (inventario inicial) y categorías
--    Cada cambio manual de existencias queda en movimientos con la
--    existencia anterior, el motivo, el origen y el empleado que lo hizo.
--    La existencia nunca queda negativa.
-- ---------------------------------------------------------------------
ALTER TABLE public.movimientos ADD COLUMN IF NOT EXISTS idempleado int REFERENCES public.empleados (id);
ALTER TABLE public.movimientos ADD COLUMN IF NOT EXISTS stockanterior numeric(20,2);
ALTER TABLE public.movimientos ADD COLUMN IF NOT EXISTS origen varchar(20);

-- Suma "cambio" (positivo = entrada, negativo = salida) a la existencia. Devuelve la existencia nueva.
CREATE OR REPLACE FUNCTION public.ajustarinventario(inv int, cambio numeric, motivo varchar, empleado int, porigen varchar)
  RETURNS numeric AS
$BODY$
DECLARE
    anterior numeric;
    nueva numeric;
BEGIN
    IF nullif(btrim(motivo), '') IS NULL THEN
        RAISE EXCEPTION 'Escriba el motivo del ajuste';
    END IF;
    IF cambio IS NULL OR cambio = 0 THEN
        RAISE EXCEPTION 'La cantidad del ajuste debe ser distinta de cero';
    END IF;
    SELECT stock INTO anterior FROM inventario WHERE id = inv FOR UPDATE;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'El producto no existe en el inventario';
    END IF;
    nueva := anterior + cambio;
    IF nueva < 0 THEN
        RAISE EXCEPTION 'La existencia no puede quedar negativa (hay %, se quieren sacar %)', anterior, -cambio;
    END IF;
    UPDATE inventario SET stock = nueva WHERE id = inv;
    INSERT INTO movimientos (cantidad, comentario, idinventario, idempleado, stockanterior, origen, fecha)
    VALUES (cambio, left(btrim(motivo), 255), inv, empleado, anterior, coalesce(porigen, 'Ajuste'), now());
    RETURN nueva;
END
$BODY$ LANGUAGE plpgsql;

-- Compatibilidad con la llamada antigua (stck positivo = salida).
CREATE OR REPLACE FUNCTION public.editarstockinventario(cod int, stck numeric, comentar varchar)
  RETURNS void AS
$$ SELECT ajustarinventario(cod, -stck, comentar, NULL, 'Ajuste') $$ LANGUAGE sql;

-- Productos para el conteo físico, ordenados por categoría o por bodega (localización).
CREATE OR REPLACE FUNCTION public.obtenerinventarioconteo(orden varchar)
  RETURNS TABLE (codinv int, codigo varchar, producto varchar, categoria varchar, bodega varchar, unidad varchar,
                 existencia numeric) AS
$$
    SELECT i.id, i.internalcod, a.nombre, c.nombre, coalesce(b.nombre, ''), u.nombre, i.stock
    FROM inventario i
    JOIN articulos a ON a.id = i.idarticulo
    JOIN categorias c ON c.id = i.idcategoria
    JOIN unidades u ON u.id = i.idunidad
    LEFT JOIN bodegas b ON b.id = i.idbodega
    WHERE coalesce(i.estado, true)
    ORDER BY CASE WHEN lower(orden) LIKE 'local%' THEN coalesce(b.nombre, '') ELSE c.nombre END, a.nombre, i.id
$$ LANGUAGE sql STABLE;

-- Aplica un conteo físico: [{"idinv": 1, "cantidad": 10}, ...]. Solo ajusta los que difieren.
CREATE OR REPLACE FUNCTION public.registrarconteo(empleado int, conteo json, motivo varchar) RETURNS int AS
$BODY$
DECLARE
    fila record;
    ajustados int := 0;
BEGIN
    IF conteo IS NULL OR json_array_length(conteo) = 0 THEN
        RAISE EXCEPTION 'No se contó ningún producto';
    END IF;
    FOR fila IN
        SELECT t.idinv, t.cantidad, i.stock
        FROM json_to_recordset(conteo) AS t(idinv int, cantidad numeric)
        JOIN inventario i ON i.id = t.idinv
        ORDER BY t.idinv
    LOOP
        IF fila.cantidad IS NULL OR fila.cantidad < 0 THEN
            RAISE EXCEPTION 'El conteo no puede ser negativo';
        END IF;
        IF fila.cantidad <> fila.stock THEN
            PERFORM ajustarinventario(fila.idinv, fila.cantidad - fila.stock,
                                      coalesce(nullif(btrim(motivo), ''), 'Conteo físico'), empleado, 'Conteo físico');
            ajustados := ajustados + 1;
        END IF;
    END LOOP;
    RETURN ajustados;
END
$BODY$ LANGUAGE plpgsql;

-- Historial de ajustes (Consultas > Ajuste de Inventario).
CREATE OR REPLACE FUNCTION public.obtenerajustes()
  RETURNS TABLE (cod int, fecha timestamp, producto varchar, categoria varchar, anterior numeric, cambio numeric,
                 nueva numeric, motivo varchar, origen varchar, usuario text) AS
$$
    SELECT m.id, m.fecha, a.nombre, c.nombre, m.stockanterior, m.cantidad, m.stockanterior + m.cantidad,
           m.comentario, coalesce(m.origen, 'Ajuste'),
           coalesce(concat_ws(' ', p.nombre, p.apellidopaterno), '')
    FROM movimientos m
    JOIN inventario i ON i.id = m.idinventario
    JOIN articulos a ON a.id = i.idarticulo
    JOIN categorias c ON c.id = i.idcategoria
    LEFT JOIN empleados e ON e.id = m.idempleado
    LEFT JOIN personas p ON p.id = e.idpersona
    ORDER BY m.fecha DESC NULLS LAST, m.id DESC
$$ LANGUAGE sql STABLE;

-- Categorías con la cantidad de productos activos (Procesos > Ajustar Categorías).
CREATE OR REPLACE FUNCTION public.obtenercategoriasproductos()
  RETURNS TABLE (cod int, nombre varchar, productos int) AS
$$
    SELECT c.id, c.nombre, count(i.id)::int
    FROM categorias c
    LEFT JOIN inventario i ON i.idcategoria = c.id AND coalesce(i.estado, true)
    WHERE c.estado
    GROUP BY c.id, c.nombre
    ORDER BY lower(c.nombre)
$$ LANGUAGE sql STABLE;

-- Pasa todos los productos de una categoría a otra. Devuelve cuántos se movieron.
CREATE OR REPLACE FUNCTION public.movercategoria(origen int, destino int) RETURNS int AS
$BODY$
DECLARE
    n int;
BEGIN
    IF origen = destino THEN
        RAISE EXCEPTION 'Elija una categoría de destino distinta';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM categorias WHERE id = destino AND estado) THEN
        RAISE EXCEPTION 'La categoría de destino no existe';
    END IF;
    UPDATE inventario SET idcategoria = destino WHERE idcategoria = origen;
    GET DIAGNOSTICS n = ROW_COUNT;
    RETURN n;
END
$BODY$ LANGUAGE plpgsql;

-- Nombre único (sin distinguir mayúsculas); si existía inactiva, se reactiva.
CREATE OR REPLACE FUNCTION public.registrarcategoria(nom varchar) RETURNS void AS
$BODY$
BEGIN
    IF nullif(btrim(nom), '') IS NULL THEN
        RAISE EXCEPTION 'Escriba el nombre de la categoría';
    END IF;
    IF EXISTS (SELECT 1 FROM categorias WHERE lower(nombre) = lower(btrim(nom)) AND estado) THEN
        RAISE EXCEPTION 'Ya existe la categoría %', btrim(nom);
    END IF;
    UPDATE categorias SET estado = true WHERE lower(nombre) = lower(btrim(nom));
    IF NOT FOUND THEN
        INSERT INTO categorias (nombre) VALUES (btrim(nom));
    END IF;
END
$BODY$ LANGUAGE plpgsql;

CREATE OR REPLACE FUNCTION public.editarcategoria(nom varchar, cod int) RETURNS void AS
$BODY$
BEGIN
    IF nullif(btrim(nom), '') IS NULL THEN
        RAISE EXCEPTION 'Escriba el nombre de la categoría';
    END IF;
    IF EXISTS (SELECT 1 FROM categorias WHERE lower(nombre) = lower(btrim(nom)) AND id <> cod) THEN
        RAISE EXCEPTION 'Ya existe la categoría %', btrim(nom);
    END IF;
    UPDATE categorias SET nombre = btrim(nom) WHERE id = cod;
END
$BODY$ LANGUAGE plpgsql;

-- No se borra una categoría con productos: quedarían ocultos en listas y reportes.
CREATE OR REPLACE FUNCTION public.eliminarcategoria(cod int) RETURNS void AS
$BODY$
DECLARE
    n int;
BEGIN
    SELECT count(*) INTO n FROM inventario WHERE idcategoria = cod AND coalesce(estado, true);
    IF n > 0 THEN
        RAISE EXCEPTION 'La categoría tiene % productos: muévalos primero a otra categoría', n;
    END IF;
    UPDATE categorias SET estado = false WHERE id = cod;
END
$BODY$ LANGUAGE plpgsql;

-- ---------------------------------------------------------------------
-- 11. Compras: registro validado, consulta con detalle, anulación y
--    catálogo de unidades de medida.
--    Una compra anulada devuelve sus productos (salida de existencias); no
--    se puede anular si parte de lo comprado ya se vendió.
-- ---------------------------------------------------------------------
ALTER TABLE public.compras ADD COLUMN IF NOT EXISTS fechaanulacion timestamp;
ALTER TABLE public.compras ADD COLUMN IF NOT EXISTS idempleadoanula int REFERENCES public.empleados (id);
ALTER TABLE public.compras ADD COLUMN IF NOT EXISTS motivoanulacion text;

CREATE OR REPLACE FUNCTION public.registrarcompra(numfact varchar, descrip text, tot numeric, empleado int,
                                                  proveedor int, detalles json)
  RETURNS void AS
$BODY$
DECLARE
    codcompra bigint;
    fila record;
    factura varchar := btrim(coalesce(numfact, ''));
BEGIN
    IF factura = '' THEN
        RAISE EXCEPTION 'Escriba el número de factura del proveedor';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM proveedores WHERE id = proveedor) THEN
        RAISE EXCEPTION 'Seleccione el proveedor';
    END IF;
    IF detalles IS NULL OR json_array_length(detalles) = 0 THEN
        RAISE EXCEPTION 'Agregue al menos un producto a la compra';
    END IF;
    IF EXISTS (SELECT 1 FROM compras c WHERE c.idproveedor = proveedor AND lower(c.nfactura) = lower(factura)
               AND coalesce(c.estado, true)) THEN
        RAISE EXCEPTION 'Ya se registró la factura % de este proveedor', factura;
    END IF;
    IF EXISTS (SELECT 1 FROM json_to_recordset(detalles) AS t(idinv int, cant numeric, precio numeric)
               WHERE t.cant IS NULL OR t.cant <= 0 OR t.precio IS NULL OR t.precio < 0) THEN
        RAISE EXCEPTION 'Las cantidades deben ser mayores que cero y los costos no pueden ser negativos';
    END IF;
    IF EXISTS (SELECT t.idinv FROM json_to_recordset(detalles) AS t(idinv int) GROUP BY t.idinv HAVING count(*) > 1) THEN
        RAISE EXCEPTION 'Un producto aparece dos veces en la compra';
    END IF;

    INSERT INTO compras (nfactura, fecha, descripcion, total, idempleado, idproveedor)
    SELECT factura, now(), nullif(btrim(descrip), ''), sum(round(t.cant * t.precio, 2)), empleado, proveedor
    FROM json_to_recordset(detalles) AS t(cant numeric, precio numeric)
    RETURNING id INTO codcompra;

    -- El importe se recalcula: cantidad x costo, para que el total cuadre siempre con el detalle.
    INSERT INTO detallecompras (idcompra, idinventario, cantidad, idunidad, preciounitario, importe)
    SELECT codcompra, t.idinv, t.cant, coalesce(t.unidad, i.idunidad), t.precio, round(t.cant * t.precio, 2)
    FROM json_to_recordset(detalles) AS t(idinv int, cant numeric, unidad int, precio numeric)
    JOIN inventario i ON i.id = t.idinv;

    FOR fila IN SELECT t.idinv, t.cant FROM json_to_recordset(detalles) AS t(idinv int, cant numeric) ORDER BY t.idinv
    LOOP
        PERFORM ajustarinventario(fila.idinv, fila.cant, 'Compra factura ' || factura, empleado, 'Compra');
    END LOOP;
END
$BODY$ LANGUAGE plpgsql;

-- Consultas > Compras.
CREATE OR REPLACE FUNCTION public.obtenercompras()
  RETURNS TABLE (cod bigint, nfactura varchar, fecha timestamp, proveedor varchar, usuario text, total numeric,
                 activa boolean, productos int, motivoanulacion text) AS
$$
    SELECT c.id, c.nfactura, c.fecha, pr.nombre, concat_ws(' ', p.nombre, p.apellidopaterno), c.total,
           coalesce(c.estado, true), (SELECT count(*)::int FROM detallecompras d WHERE d.idcompra = c.id),
           c.motivoanulacion
    FROM compras c
    JOIN proveedores pr ON pr.id = c.idproveedor
    LEFT JOIN empleados e ON e.id = c.idempleado
    LEFT JOIN personas p ON p.id = e.idpersona
    ORDER BY c.fecha DESC, c.id DESC
$$ LANGUAGE sql STABLE;

CREATE OR REPLACE FUNCTION public.obtenerdetallecompraconsulta(cod bigint)
  RETURNS TABLE (codigo varchar, producto varchar, unidad varchar, cantidad numeric, costo numeric, importe numeric) AS
$$
    SELECT i.internalcod, a.nombre, coalesce(u.nombre, ''), d.cantidad, d.preciounitario, d.importe
    FROM detallecompras d
    JOIN inventario i ON i.id = d.idinventario
    JOIN articulos a ON a.id = i.idarticulo
    LEFT JOIN unidades u ON u.id = coalesce(d.idunidad, i.idunidad)
    WHERE d.idcompra = cod
    ORDER BY a.nombre
$$ LANGUAGE sql STABLE;

CREATE OR REPLACE FUNCTION public.anularcompra(cod bigint, empleado int, motivo varchar) RETURNS void AS
$BODY$
DECLARE
    compra record;
    fila record;
BEGIN
    SELECT * INTO compra FROM compras WHERE id = cod FOR UPDATE;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'La compra no existe';
    END IF;
    IF NOT coalesce(compra.estado, true) THEN
        RAISE EXCEPTION 'La compra % ya está anulada', compra.nfactura;
    END IF;
    IF nullif(btrim(motivo), '') IS NULL THEN
        RAISE EXCEPTION 'Escriba el motivo de la anulación';
    END IF;
    FOR fila IN
        SELECT d.idinventario, d.cantidad, i.stock, a.nombre
        FROM detallecompras d
        JOIN inventario i ON i.id = d.idinventario
        JOIN articulos a ON a.id = i.idarticulo
        WHERE d.idcompra = cod
        ORDER BY d.idinventario
    LOOP
        IF fila.stock < fila.cantidad THEN
            RAISE EXCEPTION 'No se puede anular: de % quedan % y la compra ingresó % (ya se vendió una parte)',
                fila.nombre, fila.stock, fila.cantidad;
        END IF;
        PERFORM ajustarinventario(fila.idinventario, -fila.cantidad, 'Anulación compra factura ' || compra.nfactura,
                                  empleado, 'Anulación compra');
    END LOOP;
    UPDATE compras SET estado = false, fechaanulacion = now(), idempleadoanula = empleado,
                       motivoanulacion = btrim(motivo)
    WHERE id = cod;
END
$BODY$ LANGUAGE plpgsql;

-- Unidades de medida (Sistema > Unidades).
CREATE OR REPLACE FUNCTION public.guardarunidad(cod int, nom varchar, abrev varchar) RETURNS int AS
$BODY$
DECLARE
    n varchar := btrim(coalesce(nom, ''));
    a varchar := btrim(coalesce(abrev, ''));
    resultado int;
BEGIN
    IF n = '' THEN
        RAISE EXCEPTION 'Escriba el nombre de la unidad';
    END IF;
    IF a = '' THEN
        a := left(n, 3);
    END IF;
    IF length(n) > 20 OR length(a) > 20 THEN
        RAISE EXCEPTION 'El nombre y la abreviatura admiten hasta 20 caracteres';
    END IF;
    IF EXISTS (SELECT 1 FROM unidades WHERE lower(nombre) = lower(n) AND id <> coalesce(cod, 0)) THEN
        RAISE EXCEPTION 'Ya existe la unidad %', n;
    END IF;
    IF coalesce(cod, 0) = 0 THEN
        INSERT INTO unidades (nombre, abreviado) VALUES (n, a) RETURNING id INTO resultado;
    ELSE
        UPDATE unidades SET nombre = n, abreviado = a WHERE id = cod RETURNING id INTO resultado;
        IF resultado IS NULL THEN
            RAISE EXCEPTION 'La unidad no existe';
        END IF;
    END IF;
    RETURN resultado;
END
$BODY$ LANGUAGE plpgsql;

CREATE OR REPLACE FUNCTION public.eliminarunidad(cod int) RETURNS void AS
$BODY$
DECLARE
    n int;
BEGIN
    SELECT count(*) INTO n FROM inventario WHERE idunidad = cod;
    IF n > 0 THEN
        RAISE EXCEPTION 'La unidad se usa en % productos: no se puede borrar', n;
    END IF;
    IF EXISTS (SELECT 1 FROM detallecompras WHERE idunidad = cod) OR EXISTS (SELECT 1 FROM detalleventas WHERE idunidad = cod)
       OR EXISTS (SELECT 1 FROM conversiones WHERE cod IN (idunidadp, idunidads)) THEN
        RAISE EXCEPTION 'La unidad aparece en compras, ventas o conversiones: no se puede borrar';
    END IF;
    DELETE FROM unidades WHERE id = cod;
END
$BODY$ LANGUAGE plpgsql;

-- ---------------------------------------------------------------------
-- 12. Alertas de inventario, bodegas, traslados, precios e importación
-- ---------------------------------------------------------------------

-- Alertas: vencidos, agotados, por vencer (dentro de "dias") y bajo el mínimo.
-- Un producto puede aparecer con dos alertas (por ejemplo, por vencer y bajo el mínimo).
CREATE OR REPLACE FUNCTION public.obteneralertasinventario(dias int)
  RETURNS TABLE (codinv int, codigo varchar, producto varchar, bodega varchar, existencia numeric, minimo int,
                 vencimiento date, diasvence int, alerta varchar, prioridad int) AS
$$
    WITH inv AS (
        SELECT i.id, i.internalcod, a.nombre, coalesce(b.nombre, '') AS bodega, i.stock, i.stockmin,
               i.fechavencimiento, (i.fechavencimiento - current_date) AS faltan
        FROM inventario i
        JOIN articulos a ON a.id = i.idarticulo
        LEFT JOIN bodegas b ON b.id = i.idbodega
        WHERE coalesce(i.estado, true) AND coalesce(a.estado, true)
    )
    SELECT * FROM (
        SELECT id, internalcod, nombre, bodega, stock, stockmin, fechavencimiento, faltan, 'Vencido'::varchar, 1
        FROM inv WHERE stock > 0 AND faltan < 0
        UNION ALL
        SELECT id, internalcod, nombre, bodega, stock, stockmin, fechavencimiento, faltan, 'Agotado'::varchar, 2
        FROM inv WHERE stock <= 0
        UNION ALL
        SELECT id, internalcod, nombre, bodega, stock, stockmin, fechavencimiento, faltan, 'Por vencer'::varchar, 3
        FROM inv WHERE stock > 0 AND faltan BETWEEN 0 AND greatest(coalesce(dias, 30), 0)
        UNION ALL
        SELECT id, internalcod, nombre, bodega, stock, stockmin, fechavencimiento, faltan, 'Bajo mínimo'::varchar, 4
        FROM inv WHERE stock > 0 AND stockmin > 0 AND stock <= stockmin
    ) t
    ORDER BY 10, 8, 3
$$ LANGUAGE sql STABLE;

-- Bodegas con cuántos productos y unidades tienen.
CREATE OR REPLACE FUNCTION public.obtenerbodegasresumen()
  RETURNS TABLE (cod int, nombre varchar, ubicacion text, activa boolean, productos int, unidades numeric) AS
$$
    SELECT b.id, b.nombre, b.ubicacion, coalesce(b.estado, true),
           count(i.id) FILTER (WHERE i.stock > 0)::int, coalesce(sum(i.stock) FILTER (WHERE i.stock > 0), 0)
    FROM bodegas b
    LEFT JOIN inventario i ON i.idbodega = b.id AND coalesce(i.estado, true)
    GROUP BY b.id, b.nombre, b.ubicacion, b.estado
    ORDER BY coalesce(b.estado, true) DESC, lower(b.nombre)
$$ LANGUAGE sql STABLE;

-- Crea (cod 0) o modifica una bodega; el nombre no se repite. Devuelve su código.
CREATE OR REPLACE FUNCTION public.guardarbodega(cod int, nom varchar, ubic text) RETURNS int AS
$BODY$
DECLARE
    n varchar := btrim(coalesce(nom, ''));
    resultado int;
BEGIN
    IF n = '' THEN
        RAISE EXCEPTION 'Escriba el nombre de la bodega';
    END IF;
    IF length(n) > 20 THEN
        RAISE EXCEPTION 'El nombre de la bodega admite hasta 20 caracteres';
    END IF;
    IF EXISTS (SELECT 1 FROM bodegas WHERE lower(nombre) = lower(n) AND id <> coalesce(cod, 0)) THEN
        RAISE EXCEPTION 'Ya existe la bodega %', n;
    END IF;
    IF coalesce(cod, 0) = 0 THEN
        INSERT INTO bodegas (nombre, ubicacion, estado) VALUES (n, coalesce(btrim(ubic), ''), true) RETURNING id INTO resultado;
    ELSE
        UPDATE bodegas SET nombre = n, ubicacion = coalesce(btrim(ubic), ''), estado = true
        WHERE id = cod RETURNING id INTO resultado;
        IF resultado IS NULL THEN
            RAISE EXCEPTION 'La bodega no existe';
        END IF;
    END IF;
    RETURN resultado;
END
$BODY$ LANGUAGE plpgsql;

-- Una bodega con existencias no se desactiva: primero se trasladan sus productos.
CREATE OR REPLACE FUNCTION public.desactivarbodega(cod int) RETURNS void AS
$BODY$
DECLARE
    n int;
BEGIN
    SELECT count(*) INTO n FROM inventario WHERE idbodega = cod AND stock > 0 AND coalesce(estado, true);
    IF n > 0 THEN
        RAISE EXCEPTION 'La bodega todavía tiene existencias (% productos): trasládelas primero a otra bodega', n;
    END IF;
    IF (SELECT count(*) FROM bodegas WHERE coalesce(estado, true) AND id <> cod) = 0 THEN
        RAISE EXCEPTION 'Debe quedar al menos una bodega activa';
    END IF;
    UPDATE bodegas SET estado = false WHERE id = cod;
END
$BODY$ LANGUAGE plpgsql;

-- Productos con existencia en una bodega (para elegir qué trasladar).
CREATE OR REPLACE FUNCTION public.obtenerinventariobodega(bodega int)
  RETURNS TABLE (codinv int, codigo varchar, producto varchar, unidad varchar, existencia numeric, vencimiento date) AS
$$
    SELECT i.id, i.internalcod, a.nombre, u.nombre, i.stock, i.fechavencimiento
    FROM inventario i
    JOIN articulos a ON a.id = i.idarticulo
    JOIN unidades u ON u.id = i.idunidad
    WHERE i.idbodega = bodega AND i.stock > 0 AND coalesce(i.estado, true)
    ORDER BY a.nombre, i.id
$$ LANGUAGE sql STABLE;

CREATE TABLE IF NOT EXISTS public.traslados (
    id serial PRIMARY KEY,
    fecha timestamp NOT NULL DEFAULT now(),
    idbodegaorigen int NOT NULL REFERENCES public.bodegas (id),
    idbodegadestino int NOT NULL REFERENCES public.bodegas (id),
    idempleado int REFERENCES public.empleados (id),
    comentario text
);
CREATE TABLE IF NOT EXISTS public.detalletraslados (
    idtraslado int NOT NULL REFERENCES public.traslados (id),
    idinvorigen int NOT NULL REFERENCES public.inventario (id),
    idinvdestino int NOT NULL REFERENCES public.inventario (id),
    cantidad numeric(20,2) NOT NULL CHECK (cantidad > 0),
    PRIMARY KEY (idtraslado, idinvorigen)
);

-- Traslada productos entre bodegas: [{"idinv": 2, "cant": 5}, ...].
-- Si el producto no existe en la bodega de destino se crea allí (mismo código, categoría,
-- unidad, mínimos, vencimiento y precios). Devuelve el número de traslado.
CREATE OR REPLACE FUNCTION public.registrartraslado(origen int, destino int, empleado int, coment text, detalles json)
  RETURNS int AS
$BODY$
DECLARE
    codtraslado int;
    fila record;
    invdestino int;
    nomorigen varchar;
    nomdestino varchar;
BEGIN
    IF origen IS NULL OR destino IS NULL OR origen = destino THEN
        RAISE EXCEPTION 'Elija bodegas de origen y destino distintas';
    END IF;
    SELECT nombre INTO nomorigen FROM bodegas WHERE id = origen AND coalesce(estado, true);
    SELECT nombre INTO nomdestino FROM bodegas WHERE id = destino AND coalesce(estado, true);
    IF nomorigen IS NULL OR nomdestino IS NULL THEN
        RAISE EXCEPTION 'La bodega de origen o de destino no existe o está desactivada';
    END IF;
    IF detalles IS NULL OR json_array_length(detalles) = 0 THEN
        RAISE EXCEPTION 'Agregue al menos un producto al traslado';
    END IF;
    IF EXISTS (SELECT 1 FROM json_to_recordset(detalles) AS t(cant numeric) WHERE t.cant IS NULL OR t.cant <= 0) THEN
        RAISE EXCEPTION 'Las cantidades a trasladar deben ser mayores que cero';
    END IF;
    IF EXISTS (SELECT t.idinv FROM json_to_recordset(detalles) AS t(idinv int) GROUP BY t.idinv HAVING count(*) > 1) THEN
        RAISE EXCEPTION 'Un producto aparece dos veces en el traslado';
    END IF;
    INSERT INTO traslados (idbodegaorigen, idbodegadestino, idempleado, comentario)
    VALUES (origen, destino, empleado, nullif(btrim(coment), ''))
    RETURNING id INTO codtraslado;

    FOR fila IN
        SELECT t.idinv, t.cant, i.idarticulo, i.idunidad, i.idbodega, a.nombre
        FROM json_to_recordset(detalles) AS t(idinv int, cant numeric)
        JOIN inventario i ON i.id = t.idinv
        JOIN articulos a ON a.id = i.idarticulo
        ORDER BY t.idinv
    LOOP
        IF fila.idbodega IS DISTINCT FROM origen THEN
            RAISE EXCEPTION '% no está en la bodega %', fila.nombre, nomorigen;
        END IF;
        SELECT i.id INTO invdestino FROM inventario i
        WHERE i.idarticulo = fila.idarticulo AND i.idunidad = fila.idunidad AND i.idbodega = destino
        ORDER BY coalesce(i.estado, true) DESC, i.id LIMIT 1;
        IF invdestino IS NULL THEN
            INSERT INTO inventario (idarticulo, idcategoria, idunidad, estado, stock, stockmin, stockmax,
                                    fechavencimiento, idbodega, internalcod)
            SELECT idarticulo, idcategoria, idunidad, true, 0, stockmin, stockmax, fechavencimiento, destino, internalcod
            FROM inventario WHERE id = fila.idinv
            RETURNING id INTO invdestino;
            INSERT INTO precios (cantidad, idinventario, estado, tipo)
            SELECT cantidad, invdestino, true, tipo FROM precios
            WHERE idinventario = fila.idinv AND coalesce(estado, true) ORDER BY id;
        ELSE
            UPDATE inventario SET estado = true WHERE id = invdestino AND NOT coalesce(estado, true);
        END IF;
        -- ajustarinventario rechaza dejar la existencia del origen en negativo.
        PERFORM ajustarinventario(fila.idinv, -fila.cant, 'Traslado N° ' || codtraslado || ' a ' || nomdestino,
                                  empleado, 'Traslado');
        PERFORM ajustarinventario(invdestino, fila.cant, 'Traslado N° ' || codtraslado || ' desde ' || nomorigen,
                                  empleado, 'Traslado');
        INSERT INTO detalletraslados (idtraslado, idinvorigen, idinvdestino, cantidad)
        VALUES (codtraslado, fila.idinv, invdestino, fila.cant);
    END LOOP;
    RETURN codtraslado;
END
$BODY$ LANGUAGE plpgsql;

CREATE OR REPLACE FUNCTION public.obtenertraslados()
  RETURNS TABLE (cod int, fecha timestamp, origen varchar, destino varchar, usuario text, productos int,
                 unidades numeric, comentario text) AS
$$
    SELECT t.id, t.fecha, bo.nombre, bd.nombre, concat_ws(' ', p.nombre, p.apellidopaterno),
           (SELECT count(*)::int FROM detalletraslados d WHERE d.idtraslado = t.id),
           (SELECT coalesce(sum(d.cantidad), 0) FROM detalletraslados d WHERE d.idtraslado = t.id),
           t.comentario
    FROM traslados t
    JOIN bodegas bo ON bo.id = t.idbodegaorigen
    JOIN bodegas bd ON bd.id = t.idbodegadestino
    LEFT JOIN empleados e ON e.id = t.idempleado
    LEFT JOIN personas p ON p.id = e.idpersona
    ORDER BY t.fecha DESC, t.id DESC
$$ LANGUAGE sql STABLE;

CREATE OR REPLACE FUNCTION public.obtenerdetalletraslado(cod int)
  RETURNS TABLE (codigo varchar, producto varchar, unidad varchar, cantidad numeric) AS
$$
    SELECT i.internalcod, a.nombre, u.nombre, d.cantidad
    FROM detalletraslados d
    JOIN inventario i ON i.id = d.idinvorigen
    JOIN articulos a ON a.id = i.idarticulo
    JOIN unidades u ON u.id = i.idunidad
    WHERE d.idtraslado = cod
    ORDER BY a.nombre
$$ LANGUAGE sql STABLE;

-- Precios: historial de cambios y actualización masiva.
CREATE TABLE IF NOT EXISTS public.historialprecios (
    id serial PRIMARY KEY,
    idprecio int NOT NULL REFERENCES public.precios (id),
    anterior numeric(20,2),
    nuevo numeric(20,2) NOT NULL,
    fecha timestamp NOT NULL DEFAULT now(),
    idempleado int REFERENCES public.empleados (id),
    motivo varchar(100)
);

-- Cada precio activo con su producto y el último costo de compra (para no vender bajo el costo).
CREATE OR REPLACE FUNCTION public.obtenerpreciosproductos()
  RETURNS TABLE (idprecio int, codinv int, codigo varchar, producto varchar, categoria varchar, bodega varchar,
                 tipo varchar, precio numeric, costo numeric) AS
$$
    SELECT pr.id, i.id, i.internalcod, a.nombre, c.nombre, coalesce(b.nombre, ''),
           coalesce(nullif(btrim(pr.tipo), ''),
                    'Precio ' || row_number() OVER (PARTITION BY i.id ORDER BY pr.id))::varchar,
           pr.cantidad,
           (SELECT d.preciounitario FROM detallecompras d JOIN compras co ON co.id = d.idcompra
            WHERE d.idinventario = i.id AND coalesce(co.estado, true)
            ORDER BY co.fecha DESC, co.id DESC LIMIT 1)
    FROM precios pr
    JOIN inventario i ON i.id = pr.idinventario
    JOIN articulos a ON a.id = i.idarticulo
    JOIN categorias c ON c.id = i.idcategoria
    LEFT JOIN bodegas b ON b.id = i.idbodega
    WHERE coalesce(pr.estado, true) AND coalesce(i.estado, true)
    ORDER BY a.nombre, i.id, pr.id
$$ LANGUAGE sql STABLE;

-- Aplica precios nuevos [{"idprecio": 1, "precio": 2.75}, ...]. Devuelve cuántos cambiaron.
CREATE OR REPLACE FUNCTION public.actualizarprecios(empleado int, cambios json, motivo varchar) RETURNS int AS
$BODY$
DECLARE
    fila record;
    n int := 0;
BEGIN
    IF cambios IS NULL OR json_array_length(cambios) = 0 THEN
        RAISE EXCEPTION 'No hay precios que actualizar';
    END IF;
    FOR fila IN
        SELECT t.idprecio, round(t.precio, 2) AS precio, p.cantidad AS anterior, a.nombre
        FROM json_to_recordset(cambios) AS t(idprecio int, precio numeric)
        JOIN precios p ON p.id = t.idprecio
        JOIN inventario i ON i.id = p.idinventario
        JOIN articulos a ON a.id = i.idarticulo
        ORDER BY t.idprecio
    LOOP
        IF fila.precio IS NULL OR fila.precio <= 0 THEN
            RAISE EXCEPTION 'El precio de % debe ser mayor que cero', fila.nombre;
        END IF;
        IF fila.precio <> fila.anterior THEN
            UPDATE precios SET cantidad = fila.precio WHERE id = fila.idprecio;
            INSERT INTO historialprecios (idprecio, anterior, nuevo, idempleado, motivo)
            VALUES (fila.idprecio, fila.anterior, fila.precio, empleado,
                    left(coalesce(nullif(btrim(motivo), ''), 'Actualización de precios'), 100));
            n := n + 1;
        END IF;
    END LOOP;
    RETURN n;
END
$BODY$ LANGUAGE plpgsql;

-- Exportación del inventario a Excel: una fila por producto y bodega, con sus precios en orden.
CREATE OR REPLACE FUNCTION public.obtenerinventarioexportar()
  RETURNS TABLE (codinv int, codigo varchar, producto varchar, descripcion text, categoria varchar, bodega varchar,
                 unidad varchar, existencia numeric, minimo int, maximo int, vencimiento date, precios numeric[]) AS
$$
    SELECT i.id, i.internalcod, a.nombre, a.descripcion, c.nombre, coalesce(b.nombre, ''), u.nombre, i.stock,
           i.stockmin, i.stockmax, i.fechavencimiento,
           coalesce((SELECT array_agg(p.cantidad ORDER BY p.id) FROM precios p
                     WHERE p.idinventario = i.id AND coalesce(p.estado, true)), '{}')
    FROM inventario i
    JOIN articulos a ON a.id = i.idarticulo
    JOIN categorias c ON c.id = i.idcategoria
    JOIN unidades u ON u.id = i.idunidad
    LEFT JOIN bodegas b ON b.id = i.idbodega
    WHERE coalesce(i.estado, true)
    ORDER BY c.nombre, a.nombre, i.id
$$ LANGUAGE sql STABLE;

-- Importación desde Excel. Cada fila: {"fila", "codigo", "producto", "descripcion", "categoria", "bodega",
-- "unidad", "existencia", "minimo", "maximo", "vencimiento", "precios": [..]}.
-- "existenciaNueva" en lugar de "existencia": solo se usa si el producto es nuevo (así un archivo
-- exportado hace días no devuelve las existencias a como estaban).
-- Un producto se identifica por código y bodega (o, sin código, por nombre y bodega): si existe se actualiza (nombre, categoría, unidad,
-- mínimos, vencimiento, precios y, si se indicó, existencia como ajuste); si no, se crea.
-- Devuelve el resultado de cada fila; si alguna tiene error la aplicación deshace todo (rollback).
CREATE OR REPLACE FUNCTION public.importarinventario(empleado int, filas json)
  RETURNS TABLE (fila int, codigo varchar, producto varchar, accion varchar, detalle text) AS
$BODY$
DECLARE
    r record;
    inv record;
    codcat int; codbod int; coduni int; codart int; codinv int;
    cambios text[];
    precio numeric;
    k int;
    idp int;
    codnuevo varchar;
    nprecios int;
BEGIN
    IF filas IS NULL OR json_array_length(filas) = 0 THEN
        RAISE EXCEPTION 'El archivo no tiene productos';
    END IF;
    FOR r IN
        SELECT (e->>'fila')::int AS nfila, nullif(btrim(e->>'codigo'), '') AS cod, nullif(btrim(e->>'producto'), '') AS prod,
               nullif(btrim(e->>'descripcion'), '') AS descr, nullif(btrim(e->>'categoria'), '') AS cat,
               nullif(btrim(e->>'bodega'), '') AS bod, nullif(btrim(e->>'unidad'), '') AS uni,
               coalesce(e->>'existencia', e->>'existenciaNueva') AS existnueva,
               e->>'existencia' AS exist, e->>'minimo' AS minimo, e->>'maximo' AS maximo,
               nullif(btrim(e->>'vencimiento'), '') AS vence, e->'precios' AS lista
        FROM json_array_elements(filas) e
    LOOP
        fila := r.nfila; codigo := r.cod; producto := r.prod; cambios := '{}';
        BEGIN
            -- Bodega: la indicada o la primera activa.
            IF r.bod IS NULL THEN
                SELECT id INTO codbod FROM bodegas WHERE coalesce(estado, true) ORDER BY id LIMIT 1;
            ELSE
                SELECT id INTO codbod FROM bodegas WHERE lower(nombre) = lower(r.bod) AND coalesce(estado, true);
                IF codbod IS NULL THEN RAISE EXCEPTION 'La bodega "%" no existe', r.bod; END IF;
            END IF;
            codcat := NULL; coduni := NULL;
            IF r.cat IS NOT NULL THEN
                SELECT id INTO codcat FROM categorias WHERE lower(nombre) = lower(r.cat) AND estado;
                IF codcat IS NULL THEN RAISE EXCEPTION 'La categoría "%" no existe', r.cat; END IF;
            END IF;
            IF r.uni IS NOT NULL THEN
                SELECT id INTO coduni FROM unidades WHERE lower(nombre) = lower(r.uni) OR lower(abreviado) = lower(r.uni)
                ORDER BY (lower(nombre) = lower(r.uni)) DESC LIMIT 1;
                IF coduni IS NULL THEN RAISE EXCEPTION 'La unidad "%" no existe', r.uni; END IF;
            END IF;
            IF r.existnueva IS NOT NULL AND (r.existnueva::numeric) < 0 THEN RAISE EXCEPTION 'La existencia no puede ser negativa'; END IF;
            IF coalesce(r.minimo::numeric, 0) < 0 OR coalesce(r.maximo::numeric, 0) < 0 THEN
                RAISE EXCEPTION 'El mínimo y el máximo no pueden ser negativos';
            END IF;
            IF r.minimo IS NOT NULL AND r.maximo IS NOT NULL AND r.maximo::numeric > 0 AND r.minimo::numeric > r.maximo::numeric THEN
                RAISE EXCEPTION 'El mínimo es mayor que el máximo';
            END IF;
            IF r.lista IS NOT NULL AND EXISTS (SELECT 1 FROM json_array_elements_text(r.lista) x WHERE x::numeric <= 0) THEN
                RAISE EXCEPTION 'Los precios deben ser mayores que cero';
            END IF;

            -- Sin código, se busca por nombre en la misma bodega (así reimportar no duplica productos).
            SELECT i.* INTO inv FROM inventario i JOIN articulos a ON a.id = i.idarticulo
            WHERE i.idbodega IS NOT DISTINCT FROM codbod
              AND CASE WHEN r.cod IS NOT NULL THEN lower(i.internalcod) = lower(r.cod) ELSE lower(a.nombre) = lower(r.prod) END
            ORDER BY coalesce(i.estado, true) DESC, i.id LIMIT 1;

            IF inv.id IS NULL THEN
                -- Producto nuevo.
                IF r.prod IS NULL THEN RAISE EXCEPTION 'Escriba el nombre del producto'; END IF;
                IF codcat IS NULL THEN RAISE EXCEPTION 'Indique la categoría del producto nuevo'; END IF;
                IF coduni IS NULL THEN RAISE EXCEPTION 'Indique la unidad del producto nuevo'; END IF;
                IF r.lista IS NULL OR json_array_length(r.lista) = 0 THEN
                    RAISE EXCEPTION 'Indique al menos un precio para el producto nuevo';
                END IF;
                codnuevo := r.cod;
                IF codnuevo IS NULL THEN
                    SELECT upper(left(r.prod, 1)) || lpad((coalesce(max(substr(internalcod, 2)::int), 0) + 1)::text, 4, '0')
                    INTO codnuevo FROM inventario
                    WHERE upper(left(internalcod, 1)) = upper(left(r.prod, 1)) AND substr(internalcod, 2) ~ '^[0-9]+$';
                END IF;
                INSERT INTO articulos (nombre, descripcion) VALUES (r.prod, r.descr) RETURNING id INTO codart;
                INSERT INTO inventario (idarticulo, idcategoria, idunidad, estado, stock, stockmin, stockmax,
                                        fechavencimiento, idbodega, internalcod)
                VALUES (codart, codcat, coduni, true, 0, coalesce(r.minimo::numeric, 0)::int,
                        coalesce(r.maximo::numeric, 0)::int, coalesce(r.vence::date, current_date + 365), codbod, codnuevo)
                RETURNING id INTO codinv;
                INSERT INTO precios (cantidad, idinventario, estado)
                SELECT round(x::numeric, 2), codinv, true FROM json_array_elements_text(r.lista) WITH ORDINALITY AS t(x, n)
                ORDER BY n;
                IF coalesce(r.existnueva::numeric, 0) > 0 THEN
                    PERFORM ajustarinventario(codinv, r.existnueva::numeric, 'Importación desde Excel', empleado, 'Importación');
                END IF;
                codigo := codnuevo;
                accion := 'Nuevo';
                detalle := 'Se crea en ' || (SELECT nombre FROM bodegas WHERE id = codbod)
                           || CASE WHEN coalesce(r.existnueva::numeric, 0) > 0 THEN ' con existencia ' || r.existnueva ELSE '' END;
            ELSE
                codinv := inv.id;
                IF r.prod IS NOT NULL AND r.prod <> (SELECT nombre FROM articulos WHERE id = inv.idarticulo) THEN
                    UPDATE articulos SET nombre = r.prod WHERE id = inv.idarticulo;
                    cambios := cambios || 'nombre'::text;
                END IF;
                IF r.descr IS NOT NULL AND r.descr IS DISTINCT FROM (SELECT descripcion FROM articulos WHERE id = inv.idarticulo) THEN
                    UPDATE articulos SET descripcion = r.descr WHERE id = inv.idarticulo;
                    cambios := cambios || 'descripción'::text;
                END IF;
                IF codcat IS NOT NULL AND codcat <> inv.idcategoria THEN
                    UPDATE inventario SET idcategoria = codcat WHERE id = codinv; cambios := cambios || 'categoría'::text;
                END IF;
                IF coduni IS NOT NULL AND coduni <> inv.idunidad THEN
                    UPDATE inventario SET idunidad = coduni WHERE id = codinv; cambios := cambios || 'unidad'::text;
                END IF;
                IF r.minimo IS NOT NULL AND r.minimo::numeric::int <> inv.stockmin THEN
                    UPDATE inventario SET stockmin = r.minimo::numeric::int WHERE id = codinv; cambios := cambios || 'mínimo'::text;
                END IF;
                IF r.maximo IS NOT NULL AND r.maximo::numeric::int <> inv.stockmax THEN
                    UPDATE inventario SET stockmax = r.maximo::numeric::int WHERE id = codinv; cambios := cambios || 'máximo'::text;
                END IF;
                IF r.vence IS NOT NULL AND r.vence::date <> inv.fechavencimiento THEN
                    UPDATE inventario SET fechavencimiento = r.vence::date WHERE id = codinv; cambios := cambios || 'vencimiento'::text;
                END IF;
                IF r.lista IS NOT NULL THEN
                    SELECT count(*) INTO nprecios FROM precios p WHERE p.idinventario = codinv AND coalesce(p.estado, true);
                    k := 0;
                    FOR precio IN SELECT round(x::numeric, 2) FROM json_array_elements_text(r.lista) WITH ORDINALITY AS t(x, n) ORDER BY n
                    LOOP
                        k := k + 1;
                        SELECT p.id INTO idp FROM precios p WHERE p.idinventario = codinv AND coalesce(p.estado, true)
                        ORDER BY p.id OFFSET k - 1 LIMIT 1;
                        IF idp IS NULL THEN
                            INSERT INTO precios (cantidad, idinventario, estado) VALUES (precio, codinv, true) RETURNING id INTO idp;
                            INSERT INTO historialprecios (idprecio, anterior, nuevo, idempleado, motivo)
                            VALUES (idp, NULL, precio, empleado, 'Importación desde Excel');
                            cambios := cambios || ('precio ' || k);
                        ELSIF (SELECT cantidad FROM precios WHERE id = idp) <> precio THEN
                            INSERT INTO historialprecios (idprecio, anterior, nuevo, idempleado, motivo)
                            SELECT idp, cantidad, precio, empleado, 'Importación desde Excel' FROM precios WHERE id = idp;
                            UPDATE precios SET cantidad = precio WHERE id = idp;
                            cambios := cambios || ('precio ' || k);
                        END IF;
                    END LOOP;
                END IF;
                IF r.exist IS NOT NULL AND r.exist::numeric <> inv.stock THEN
                    PERFORM ajustarinventario(codinv, r.exist::numeric - inv.stock, 'Importación desde Excel', empleado, 'Importación');
                    cambios := cambios || ('existencia ' || inv.stock::text || ' → ' || r.exist);
                END IF;
                IF NOT coalesce(inv.estado, true) THEN
                    UPDATE inventario SET estado = true WHERE id = codinv; cambios := cambios || 'reactivado'::text;
                END IF;
                producto := coalesce(r.prod, (SELECT nombre FROM articulos WHERE id = inv.idarticulo));
                accion := CASE WHEN cardinality(cambios) = 0 THEN 'Sin cambios' ELSE 'Actualizar' END;
                detalle := array_to_string(cambios, ', ');
            END IF;
        EXCEPTION
            WHEN raise_exception OR invalid_text_representation OR invalid_datetime_format OR datetime_field_overflow
                 OR numeric_value_out_of_range THEN
                accion := 'Error';
                detalle := CASE WHEN SQLSTATE = 'P0001' THEN SQLERRM ELSE 'Dato no válido: ' || SQLERRM END;
        END;
        inv := NULL;
        RETURN NEXT;
    END LOOP;
END
$BODY$ LANGUAGE plpgsql;

-- ---------------------------------------------------------------------
-- 13. Permisos del usuario de la aplicación sobre las tablas nuevas
--    Si la aplicación se conecta con un usuario propio (por ejemplo,
--    farmacia_app) se le dan los mismos permisos sobre las tablas creadas
--    por este script.
-- ---------------------------------------------------------------------
DO $$
DECLARE
    r record;
BEGIN
    FOR r IN
        SELECT DISTINCT g.grantee FROM information_schema.role_table_grants g
        WHERE g.table_schema = 'public' AND g.table_name = 'ventas' AND g.privilege_type = 'INSERT'
          AND g.grantee NOT IN ('PUBLIC', current_user)
          AND EXISTS (SELECT 1 FROM pg_roles ro WHERE ro.rolname = g.grantee AND NOT ro.rolsuper)
    LOOP
        EXECUTE format('GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA public TO %I', r.grantee);
        EXECUTE format('GRANT USAGE, SELECT ON ALL SEQUENCES IN SCHEMA public TO %I', r.grantee);
    END LOOP;
END $$;
