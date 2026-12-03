-- Verificación automática de la base de datos del escritorio (usada por CI).
-- Falla con ERROR si algo no está como se espera. No usar sobre una base con datos reales:
-- cambia la clave del usuario de pruebas indicado.
\set ON_ERROR_STOP on
DO $$
DECLARE
    u varchar;
BEGIN
    SELECT nickname INTO u FROM admin_usuarios ORDER BY nickname LIMIT 1;
    IF u IS NULL THEN RAISE EXCEPTION 'No hay usuarios en admin_usuarios'; END IF;

    -- Clave antigua (MD5 con sal fija, formato 2017): debe aceptarse y migrarse a bcrypt.
    UPDATE admin_usuarios SET clave = md5('Prueba2026!' || u || 'ok'), estado = TRUE WHERE nickname = u;
    IF login(u, 'otra') THEN RAISE EXCEPTION 'login aceptó una clave incorrecta (MD5)'; END IF;
    IF NOT login(u, 'Prueba2026!') THEN RAISE EXCEPTION 'login rechazó la clave MD5 correcta'; END IF;
    IF (SELECT left(clave, 4) FROM admin_usuarios WHERE nickname = u) <> '$2a$' THEN
        RAISE EXCEPTION 'la clave no se migró a bcrypt';
    END IF;
    IF NOT login(u, 'Prueba2026!') THEN RAISE EXCEPTION 'login falló tras migrar a bcrypt'; END IF;
    IF login(u, 'Prueba2026?') THEN RAISE EXCEPTION 'login aceptó una clave incorrecta (bcrypt)'; END IF;

    IF to_regprocedure('cargarpermisos(integer)') IS NULL THEN RAISE EXCEPTION 'falta cargarpermisos()'; END IF;
    PERFORM * FROM obtenermovimientos();
    RAISE NOTICE 'Verificación correcta (usuario de prueba: %)', u;
END $$;

-- División territorial vigente desde el 1 de mayo de 2024 (bd_SistFarmaciaDistritos.sql).
DO $$
DECLARE
    deptos int; munis int; dists int;
    cliente int; persona int; distrito int; tel int;
BEGIN
    SELECT count(*) INTO deptos FROM departamentos;
    SELECT count(*) INTO munis FROM municipios;
    SELECT count(*) INTO dists FROM distritos;
    IF (deptos, munis, dists) <> (14, 44, 262) THEN
        RAISE EXCEPTION 'División territorial incorrecta: % departamentos, % municipios, % distritos', deptos, munis, dists;
    END IF;
    IF EXISTS (SELECT 1 FROM departamentos d WHERE NOT EXISTS (SELECT 1 FROM municipios m WHERE m.iddepartamento = d.id)) THEN
        RAISE EXCEPTION 'Hay departamentos sin municipios';
    END IF;
    IF EXISTS (SELECT 1 FROM personas WHERE iddistrito IS NULL) THEN
        RAISE EXCEPTION 'Hay personas sin distrito tras la migración';
    END IF;
    IF EXISTS (SELECT 1 FROM personas p JOIN distritos x ON x.id = p.iddistrito WHERE p.idmunicipio <> x.idmunicipio) THEN
        RAISE EXCEPTION 'El municipio de alguna persona no corresponde a su distrito';
    END IF;
    IF (SELECT count(*) FROM obtenerdivisionterritorial()) <> 262 THEN
        RAISE EXCEPTION 'obtenerdivisionterritorial() no devuelve los 262 distritos';
    END IF;

    -- Alta de cliente sin teléfonos (antes fallaba por numero NOT NULL) y con distrito.
    SELECT x.id INTO distrito FROM distritos x JOIN municipios m ON m.id = x.idmunicipio
    WHERE x.nombre = 'Mejicanos' AND m.nombre = 'San Salvador Centro';
    PERFORM registrarcliente('Verificacion', 'Cliente', 'CI', NULL, NULL, 'F', NULL, 'Dirección', NULL, distrito,
        '[{"cod":0,"num":null,"tip":"Casa"},{"cod":0,"num":"7777-8888","tip":"Celular"}]');
    SELECT c.id, p.id INTO cliente, persona FROM clientes c JOIN personas p ON p.id = c.idpersona WHERE p.nombre = 'Verificacion';
    IF (SELECT m.nombre FROM personas p JOIN municipios m ON m.id = p.idmunicipio WHERE p.id = persona) <> 'San Salvador Centro' THEN
        RAISE EXCEPTION 'El trigger no derivó el municipio desde el distrito';
    END IF;
    IF (SELECT count(*) FROM telefonos WHERE idpersona = persona) <> 1 THEN
        RAISE EXCEPTION 'registrarcliente guardó teléfonos vacíos';
    END IF;

    -- Edición: el teléfono existente se actualiza por código (no se duplica) o se desactiva si queda vacío.
    SELECT id INTO tel FROM telefonos WHERE idpersona = persona;
    SELECT x.id INTO distrito FROM distritos x WHERE x.nombre = 'Santa Ana' LIMIT 1;
    PERFORM editarcliente(cliente, 'Verificacion', 'Cliente', 'CI', NULL, NULL, 'F', NULL, 'Dirección', NULL, distrito,
        json_build_array(json_build_object('cod', tel, 'num', NULL, 'tip', 'Celular'),
                         json_build_object('cod', 0, 'num', '2222-1111', 'tip', 'Casa')));
    IF (SELECT string_agg(tipo || ':' || estado, ' ' ORDER BY tipo) FROM telefonos WHERE idpersona = persona) <> 'Casa:true Celular:false' THEN
        RAISE EXCEPTION 'editarcliente no actualizó los teléfonos por código';
    END IF;
    IF (SELECT idmunicipio FROM personas WHERE id = persona) <> (SELECT idmunicipio FROM distritos WHERE id = distrito) THEN
        RAISE EXCEPTION 'Al cambiar de distrito no se actualizó el municipio';
    END IF;
    RAISE NOTICE 'División territorial correcta: % / % / %', deptos, munis, dists;
END $$;

-- Ventas con tipo de documento, categorías y menús (bd_SistFarmaciaMejoras.sql).
DO $$
DECLARE
    inv int; antes numeric; venta int;
BEGIN
    SELECT id, stock INTO inv, antes FROM inventario WHERE estado ORDER BY id LIMIT 1;
    -- Sin caja abierta no se puede vender.
    BEGIN
        PERFORM registrarventa(1, 1, 1, 0, NULL, '', json_build_array(json_build_object(
            'idinv', inv, 'cant', 1, 'unidad', 1, 'precio', 1, 'imp', 1, 'descpor', 0)), 1, 0, 'SIN-CAJA', 1, 1);
        RAISE EXCEPTION 'Se registró una venta con la caja cerrada';
    EXCEPTION WHEN raise_exception THEN
        IF SQLERRM NOT LIKE 'La caja está cerrada%' THEN RAISE; END IF;
    END;
    PERFORM abrircaja(1, 1, 50);
    PERFORM guardardatosfiscales(1, '123456-7', '0614-010190-101-1', 'Venta al por menor');
    PERFORM registrarventa(1, 1, 3.39, 1.61, NULL, 'TRES 39/100', json_build_array(json_build_object(
        'idinv', inv, 'cant', 2, 'unidad', (SELECT idunidad FROM inventario WHERE id = inv), 'precio', 1.5, 'imp', 3, 'descpor', 0)),
        3.00, 0.39, 'CF-CI', 3);
    SELECT id INTO venta FROM ventas WHERE nfactura = 'CF-CI';
    IF (SELECT idtipoventa FROM ventas WHERE id = venta) <> 3 THEN RAISE EXCEPTION 'La venta no guardó su tipo de documento'; END IF;
    IF (SELECT stock FROM inventario WHERE id = inv) <> antes - 2 THEN RAISE EXCEPTION 'La venta no descontó el inventario'; END IF;
    IF (SELECT idcorte FROM ventas WHERE id = venta) <> turnoabierto(1) THEN RAISE EXCEPTION 'La venta no quedó en el turno abierto'; END IF;
    IF NOT EXISTS (SELECT 1 FROM obtenerventas() WHERE cod = venta AND tipo = 3) THEN
        RAISE EXCEPTION 'obtenerventas() no devuelve el tipo de la venta';
    END IF;
    BEGIN
        PERFORM registrarventa(1, 1, 0, 0, NULL, '', '[]', 0, 0, 'VACIA', 1);
        RAISE EXCEPTION 'Se registró una venta sin productos';
    EXCEPTION WHEN raise_exception THEN
        IF SQLERRM <> 'La venta no tiene productos' THEN RAISE; END IF;
    END;

    PERFORM registrarcategoria('Categoría CI');
    IF NOT (SELECT estado FROM categorias WHERE nombre = 'Categoría CI') THEN RAISE EXCEPTION 'La categoría nueva quedó inactiva'; END IF;

    IF EXISTS (SELECT 1 FROM admin_niveles n CROSS JOIN admin_menus m
               WHERE NOT EXISTS (SELECT 1 FROM admin_permisos p WHERE p.idnivel = n.id AND p.idmenu = m.id)) THEN
        RAISE EXCEPTION 'Hay menús sin fila de permiso para algún rol';
    END IF;
    IF (SELECT count(*) FROM obtenermenus()) <> (SELECT count(*) FROM admin_menus) THEN
        RAISE EXCEPTION 'obtenermenus() no devuelve todos los menús';
    END IF;
    RAISE NOTICE 'Ventas, categorías y menús correctos';
END $$;

-- Caja: entradas/salidas, devolución al anular, resumen y cierre.
DO $$
DECLARE
    turno int; venta bigint; inv int; antes numeric; r record; c record;
BEGIN
    turno := turnoabierto(1);
    IF turno IS NULL THEN RAISE EXCEPTION 'No quedó abierto el turno de la prueba anterior'; END IF;
    PERFORM registrarmovimientocaja(1, 1, 'E', 20, 'Cambio');
    PERFORM registrarmovimientocaja(1, 1, 'S', 5, 'Pago de agua');
    BEGIN
        PERFORM registrarmovimientocaja(1, 1, 'S', 100000, 'Demasiado');
        RAISE EXCEPTION 'Se permitió una salida mayor que el efectivo';
    EXCEPTION WHEN raise_exception THEN
        IF SQLERRM <> 'No hay suficiente efectivo en caja para esa salida' THEN RAISE; END IF;
    END;
    SELECT id INTO venta FROM ventas WHERE nfactura = 'CF-CI';
    SELECT idinventario INTO inv FROM detalleventas WHERE idventa = venta LIMIT 1;
    SELECT stock INTO antes FROM inventario WHERE id = inv;
    PERFORM anularventas(venta);
    IF (SELECT stock FROM inventario WHERE id = inv) <> antes + 2 THEN RAISE EXCEPTION 'Anular no devolvió el inventario'; END IF;
    SELECT * INTO r FROM resumencaja(ARRAY[turno]);
    IF (r.fondo, r.ventas, r.devoluciones, r.entradas, r.salidas, r.esperado) <> (50.00, 3.39, 3.39, 20.00, 5.00, 65.00) THEN
        RAISE EXCEPTION 'Resumen de caja incorrecto: %', r;
    END IF;
    SELECT * INTO c FROM cerrarcaja(turno, 1, 60, 'prueba');
    IF (c.calculado, c.diferencia) <> (65.00, -5.00) THEN RAISE EXCEPTION 'Cierre incorrecto: %', c; END IF;
    IF turnoabierto(1) IS NOT NULL THEN RAISE EXCEPTION 'La caja siguió abierta tras el cierre'; END IF;
    RAISE NOTICE 'Caja correcta';
END $$;

-- Consumidor final, Crédito Fiscal con datos del cliente y numeración de documentos.
DO $$
DECLARE
    inv int; uni int; det json; turno int; v1 bigint; v2 bigint; sincf int; sig int;
BEGIN
    SELECT id, idunidad INTO inv, uni FROM inventario WHERE estado ORDER BY id LIMIT 1;
    det := json_build_array(json_build_object('idinv', inv, 'cant', 1, 'unidad', uni, 'precio', 1, 'imp', 1, 'descpor', 0));
    turno := abrircaja(1, 1, 10);
    sig := siguientenumerodocumento(1)::int;
    -- Ticket a consumidor final (cliente 0) y sin número: la base asigna el siguiente.
    v1 := registrarventa(0, 1, 1, 0, NULL, 'UNO 00/100', det, 1, 0, '', 1, 1);
    IF (SELECT idcliente FROM ventas WHERE id = v1) IS NOT NULL THEN RAISE EXCEPTION 'La venta a consumidor final guardó un cliente'; END IF;
    IF numerodocumento(v1) <> sig::varchar THEN RAISE EXCEPTION 'El ticket no tomó el número %: %', sig, numerodocumento(v1); END IF;
    v2 := registrarventa(0, 1, 1, 0, NULL, 'UNO 00/100', det, 1, 0, '', 1, 1);
    IF numerodocumento(v2) <> (sig + 1)::varchar THEN RAISE EXCEPTION 'El segundo ticket no tomó el número siguiente'; END IF;
    -- Factura: el número del talonario es obligatorio y no se repite.
    PERFORM registrarventa(0, 1, 1, 0, NULL, 'UNO 00/100', det, 1, 0, '900001', 2, 1);
    BEGIN
        PERFORM registrarventa(0, 1, 1, 0, NULL, 'UNO 00/100', det, 1, 0, '900001', 2, 1);
        RAISE EXCEPTION 'Se repitió el número de factura';
    EXCEPTION WHEN raise_exception THEN
        IF SQLERRM NOT LIKE 'Ya existe un documento Factura con el número 900001' THEN RAISE; END IF;
    END;
    BEGIN
        PERFORM registrarventa(0, 1, 1, 0, NULL, 'UNO 00/100', det, 1, 0, ' ', 2, 1);
        RAISE EXCEPTION 'Se registró una factura sin número';
    EXCEPTION WHEN raise_exception THEN
        IF SQLERRM NOT LIKE 'Escriba el número de Factura%' THEN RAISE; END IF;
    END;
    IF siguientenumerodocumento(2) <> '900002' THEN RAISE EXCEPTION 'Número sugerido de factura incorrecto'; END IF;
    -- Crédito Fiscal: no se emite a consumidor final ni a un cliente sin NRC.
    BEGIN
        PERFORM registrarventa(0, 1, 1.13, 0, NULL, '', det, 1, 0.13, 'CCF-CF', 3, 1);
        RAISE EXCEPTION 'Se emitió un crédito fiscal a consumidor final';
    EXCEPTION WHEN raise_exception THEN
        IF SQLERRM NOT LIKE 'El Crédito Fiscal requiere%' THEN RAISE; END IF;
    END;
    UPDATE clientes SET nrc = NULL WHERE id = 1;
    BEGIN
        PERFORM registrarventa(1, 1, 1.13, 0, NULL, '', det, 1, 0.13, 'CCF-SIN', 3, 1);
        RAISE EXCEPTION 'Se emitió un crédito fiscal a un cliente sin NRC';
    EXCEPTION WHEN raise_exception THEN
        IF SQLERRM NOT LIKE 'El Crédito Fiscal requiere%' THEN RAISE; END IF;
    END;
    BEGIN
        PERFORM guardardatosfiscales(1, ' ', '0614', 'Giro');
        RAISE EXCEPTION 'Se guardaron datos fiscales sin NRC';
    EXCEPTION WHEN raise_exception THEN
        IF SQLERRM <> 'Escriba el NRC del cliente' THEN RAISE; END IF;
    END;
    PERFORM guardardatosfiscales(1, '123456-7', '0614-010190-101-1', 'Venta al por menor');
    IF (SELECT nrc FROM obtenerdatosfiscales(1)) <> '123456-7' THEN RAISE EXCEPTION 'No se guardó el NRC'; END IF;
    PERFORM registrarventa(1, 1, 1.13, 0, NULL, '', det, 1, 0.13, 'CCF-CON', 3, 1);
    PERFORM cerrarcaja(turno, 1, 13, NULL);
    RAISE NOTICE 'Consumidor final, crédito fiscal y numeración correctos';
END $$;
