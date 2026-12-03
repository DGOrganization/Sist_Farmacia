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
BEGIN
    IF detalles IS NULL OR json_array_length(detalles) = 0 THEN
        RAISE EXCEPTION 'La venta no tiene productos';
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
