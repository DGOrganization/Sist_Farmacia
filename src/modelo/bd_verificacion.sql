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

-- Usuarios: alta con rol, edición, validaciones y protección del último administrador.
DO $$
DECLARE
    dis int; adm int; nick varchar; e int;
BEGIN
    SELECT id INTO dis FROM distritos ORDER BY id LIMIT 1;
    SELECT id INTO adm FROM admin_niveles WHERE lower(nombre) = 'administrador';
    PERFORM guardarusuario(true, 'verif.usr', 'Clave2026!', adm, true, 'Vera', 'Prueba', '', '', '', 'F', NULL,
                           'Calle 1', '', dis, '7000-0000');
    IF NOT login('verif.usr', 'Clave2026!') THEN RAISE EXCEPTION 'El usuario nuevo no puede iniciar sesión'; END IF;
    IF (SELECT telefono FROM obtenerdatosusuario('verif.usr')) <> '7000-0000' THEN RAISE EXCEPTION 'No se guardó el teléfono'; END IF;
    BEGIN
        PERFORM guardarusuario(true, 'verif.usr', 'Clave2026!', adm, true, 'Otra', 'Persona', '', '', '', 'M', NULL,
                               '', '', dis, '');
        RAISE EXCEPTION 'Se repitió el usuario';
    EXCEPTION WHEN raise_exception THEN
        IF SQLERRM <> 'Ya existe el usuario verif.usr' THEN RAISE; END IF;
    END;
    BEGIN
        PERFORM guardarusuario(true, 'verif.dos', 'corta', adm, true, 'Otra', 'Persona', '', '', '', 'M', NULL,
                               '', '', dis, '');
        RAISE EXCEPTION 'Se aceptó una clave corta';
    EXCEPTION WHEN raise_exception THEN
        IF SQLERRM NOT LIKE '%8 caracteres%' THEN RAISE; END IF;
    END;
    -- Editar sin clave conserva la clave.
    PERFORM guardarusuario(false, 'verif.usr', '', adm, true, 'Vera', 'Prueba', 'Dos', '', '', 'F', NULL,
                           'Calle 2', '', dis, '7000-0000');
    IF NOT login('verif.usr', 'Clave2026!') THEN RAISE EXCEPTION 'Editar sin clave cambió la clave'; END IF;
    BEGIN
        PERFORM eliminarusuario('verif.usr', 'verif.usr');
        RAISE EXCEPTION 'Se borró el usuario con sesión iniciada';
    EXCEPTION WHEN raise_exception THEN
        IF SQLERRM <> 'No puede borrar el usuario con el que inició sesión' THEN RAISE; END IF;
    END;
    SELECT idempleado INTO e FROM admin_usuarios WHERE nickname = 'verif.usr';
    PERFORM eliminarusuario('verif.usr', 'otro');
    IF EXISTS (SELECT 1 FROM admin_usuarios WHERE nickname = 'verif.usr') OR (SELECT estado FROM empleados WHERE id = e) THEN
        RAISE EXCEPTION 'No se borró el usuario o su empleado sigue activo';
    END IF;
    -- No se puede dejar el sistema sin administradores.
    BEGIN
        FOR nick IN SELECT u.nickname FROM admin_usuarios u WHERE u.idnivel = adm AND u.estado LOOP
            PERFORM eliminarusuario(nick, 'otro');
        END LOOP;
        RAISE EXCEPTION 'Se borraron todos los administradores';
    EXCEPTION WHEN raise_exception THEN
        IF SQLERRM <> 'Debe quedar al menos un usuario Administrador activo' THEN RAISE; END IF;
    END;
    RAISE NOTICE 'Usuarios correctos';
END $$;

-- Inventario: ajustes, conteo físico y categorías.
DO $$
DECLARE
    inv int; cat int; antes numeric; c1 int; c2 int; n int;
BEGIN
    SELECT id, idcategoria INTO inv, cat FROM inventario WHERE coalesce(estado, true) ORDER BY id LIMIT 1;
    UPDATE inventario SET stock = 10 WHERE id = inv;
    IF ajustarinventario(inv, 5, 'Regalo del proveedor', 1, 'Ajuste') <> 15 THEN RAISE EXCEPTION 'Entrada mal sumada'; END IF;
    IF ajustarinventario(inv, -3, 'Vencidos', 1, 'Ajuste') <> 12 THEN RAISE EXCEPTION 'Salida mal restada'; END IF;
    BEGIN
        PERFORM ajustarinventario(inv, -13, 'Vencidos', 1, 'Ajuste');
        RAISE EXCEPTION 'La existencia quedó negativa';
    EXCEPTION WHEN raise_exception THEN
        IF SQLERRM NOT LIKE 'La existencia no puede quedar negativa%' THEN RAISE; END IF;
    END;
    BEGIN
        PERFORM ajustarinventario(inv, 1, ' ', 1, 'Ajuste');
        RAISE EXCEPTION 'Se aceptó un ajuste sin motivo';
    EXCEPTION WHEN raise_exception THEN
        IF SQLERRM <> 'Escriba el motivo del ajuste' THEN RAISE; END IF;
    END;
    -- Compatibilidad con la llamada antigua: stck positivo = salida.
    PERFORM editarstockinventario(inv, 2, 'Llamada antigua');
    IF (SELECT stock FROM inventario WHERE id = inv) <> 10 THEN RAISE EXCEPTION 'editarstockinventario no restó'; END IF;
    -- Conteo: solo se ajusta lo que difiere.
    n := registrarconteo(1, json_build_array(json_build_object('idinv', inv, 'cantidad', 7)), 'Conteo verificación');
    IF n <> 1 OR (SELECT stock FROM inventario WHERE id = inv) <> 7 THEN RAISE EXCEPTION 'El conteo no ajustó la existencia'; END IF;
    n := registrarconteo(1, json_build_array(json_build_object('idinv', inv, 'cantidad', 7)), 'Conteo verificación');
    IF n <> 0 THEN RAISE EXCEPTION 'El conteo ajustó un producto sin diferencia'; END IF;
    IF NOT EXISTS (SELECT 1 FROM obtenerajustes() WHERE origen = 'Conteo físico' AND anterior = 10 AND cambio = -3 AND nueva = 7) THEN
        RAISE EXCEPTION 'El historial no muestra el conteo';
    END IF;
    -- Categorías: nombre único, mover productos y no borrar con productos.
    PERFORM registrarcategoria('Verificación A');
    BEGIN
        PERFORM registrarcategoria('verificación a');
        RAISE EXCEPTION 'Se repitió la categoría';
    EXCEPTION WHEN raise_exception THEN
        IF SQLERRM NOT LIKE 'Ya existe la categoría%' THEN RAISE; END IF;
    END;
    SELECT id INTO c1 FROM categorias WHERE nombre = 'Verificación A';
    n := movercategoria(cat, c1);
    IF n < 1 OR EXISTS (SELECT 1 FROM inventario WHERE idcategoria = cat) THEN RAISE EXCEPTION 'No se movieron los productos'; END IF;
    BEGIN
        PERFORM eliminarcategoria(c1);
        RAISE EXCEPTION 'Se borró una categoría con productos';
    EXCEPTION WHEN raise_exception THEN
        IF SQLERRM NOT LIKE 'La categoría tiene % productos%' THEN RAISE; END IF;
    END;
    PERFORM movercategoria(c1, cat);
    PERFORM eliminarcategoria(c1);
    IF (SELECT estado FROM categorias WHERE id = c1) THEN RAISE EXCEPTION 'No se borró la categoría vacía'; END IF;
    RAISE NOTICE 'Inventario y categorías correctos';
END $$;

-- Compras: registro, factura repetida, anulación y unidades de medida.
DO $$
DECLARE
    inv int; uni int; prov int; antes numeric; cod bigint; u int;
BEGIN
    SELECT id, idunidad, stock INTO inv, uni, antes FROM inventario WHERE coalesce(estado, true) ORDER BY id LIMIT 1;
    SELECT id INTO prov FROM proveedores ORDER BY id LIMIT 1;
    PERFORM registrarcompra('VERIF-1', '', 0, 1, prov,
        json_build_array(json_build_object('idinv', inv, 'cant', 4, 'unidad', uni, 'precio', 1.5, 'imp', 0)));
    SELECT id INTO cod FROM compras WHERE nfactura = 'VERIF-1';
    IF (SELECT total FROM compras WHERE id = cod) <> 6 THEN RAISE EXCEPTION 'El total de la compra no se recalculó'; END IF;
    IF (SELECT stock FROM inventario WHERE id = inv) <> antes + 4 THEN RAISE EXCEPTION 'La compra no sumó existencias'; END IF;
    IF (SELECT importe FROM obtenerdetallecompraconsulta(cod)) <> 6 THEN RAISE EXCEPTION 'Detalle de compra incorrecto'; END IF;
    BEGIN
        PERFORM registrarcompra('verif-1', '', 0, 1, prov,
            json_build_array(json_build_object('idinv', inv, 'cant', 1, 'unidad', uni, 'precio', 1, 'imp', 1)));
        RAISE EXCEPTION 'Se repitió la factura del proveedor';
    EXCEPTION WHEN raise_exception THEN
        IF SQLERRM NOT LIKE 'Ya se registró la factura%' THEN RAISE; END IF;
    END;
    BEGIN
        PERFORM registrarcompra('VERIF-2', '', 0, 1, prov,
            json_build_array(json_build_object('idinv', inv, 'cant', 0, 'unidad', uni, 'precio', 1, 'imp', 0)));
        RAISE EXCEPTION 'Se aceptó una cantidad cero';
    EXCEPTION WHEN raise_exception THEN
        IF SQLERRM NOT LIKE 'Las cantidades deben ser mayores que cero%' THEN RAISE; END IF;
    END;
    -- Si ya se vendió parte de lo comprado no se puede anular.
    PERFORM ajustarinventario(inv, -(antes + 1), 'Simula venta', 1, 'Ajuste');
    BEGIN
        PERFORM anularcompra(cod, 1, 'Error');
        RAISE EXCEPTION 'Se anuló una compra ya vendida';
    EXCEPTION WHEN raise_exception THEN
        IF SQLERRM NOT LIKE 'No se puede anular:%' THEN RAISE; END IF;
    END;
    PERFORM ajustarinventario(inv, antes + 1, 'Deshace simulación', 1, 'Ajuste');
    PERFORM anularcompra(cod, 1, 'Factura equivocada');
    IF (SELECT stock FROM inventario WHERE id = inv) <> antes THEN RAISE EXCEPTION 'La anulación no devolvió existencias'; END IF;
    IF (SELECT o.activa FROM obtenercompras() o WHERE o.nfactura = 'VERIF-1') THEN RAISE EXCEPTION 'obtenercompras no muestra la anulación'; END IF;
    IF (SELECT estado FROM compras WHERE id = cod) THEN RAISE EXCEPTION 'La compra sigue vigente'; END IF;
    BEGIN
        PERFORM anularcompra(cod, 1, 'Otra vez');
        RAISE EXCEPTION 'Se anuló dos veces';
    EXCEPTION WHEN raise_exception THEN
        IF SQLERRM NOT LIKE '%ya está anulada' THEN RAISE; END IF;
    END;
    -- Unidades.
    u := guardarunidad(0, 'Verificación', 'Ver');
    BEGIN
        PERFORM guardarunidad(0, 'VERIFICACIÓN', 'V');
        RAISE EXCEPTION 'Se repitió la unidad';
    EXCEPTION WHEN raise_exception THEN
        IF SQLERRM NOT LIKE 'Ya existe la unidad%' THEN RAISE; END IF;
    END;
    PERFORM guardarunidad(u, 'Verificación 2', 'V2');
    IF (SELECT abreviado FROM unidades WHERE id = u) <> 'V2' THEN RAISE EXCEPTION 'No se editó la unidad'; END IF;
    BEGIN
        PERFORM eliminarunidad(uni);
        RAISE EXCEPTION 'Se borró una unidad en uso';
    EXCEPTION WHEN raise_exception THEN
        IF SQLERRM NOT LIKE '%no se puede borrar' THEN RAISE; END IF;
    END;
    PERFORM eliminarunidad(u);
    RAISE NOTICE 'Compras y unidades correctas';
END $$;

-- Ventas: no se vende más de lo que hay en existencia (sumando el mismo producto en varias líneas).
DO $$
DECLARE
    inv int; uni int; turno int; v bigint;
BEGIN
    SELECT id, idunidad INTO inv, uni FROM inventario WHERE coalesce(estado, true) ORDER BY id LIMIT 1;
    UPDATE inventario SET stock = 3 WHERE id = inv;
    turno := coalesce(turnoabierto(1), abrircaja(1, 1, 10));
    BEGIN
        PERFORM registrarventa(0, 1, 4, 0, NULL, '', json_build_array(
            json_build_object('idinv', inv, 'cant', 4, 'unidad', uni, 'precio', 1, 'imp', 4, 'descpor', 0)), 4, 0, '', 1, 1);
        RAISE EXCEPTION 'Se vendió más de la existencia';
    EXCEPTION WHEN raise_exception THEN
        IF SQLERRM NOT LIKE 'No hay suficiente existencia de %: hay 3.00, se quieren vender 4' THEN RAISE; END IF;
    END;
    BEGIN
        PERFORM registrarventa(0, 1, 0, 0, NULL, '', json_build_array(
            json_build_object('idinv', inv, 'cant', 0, 'unidad', uni, 'precio', 1, 'imp', 0, 'descpor', 0)), 0, 0, '', 1, 1);
        RAISE EXCEPTION 'Se vendió una cantidad cero';
    EXCEPTION WHEN raise_exception THEN
        IF SQLERRM <> 'Las cantidades a vender deben ser mayores que cero' THEN RAISE; END IF;
    END;
    v := registrarventa(0, 1, 3, 0, NULL, '', json_build_array(
        json_build_object('idinv', inv, 'cant', 3, 'unidad', uni, 'precio', 1, 'imp', 3, 'descpor', 0)), 3, 0, '', 1, 1);
    IF (SELECT stock FROM inventario WHERE id = inv) <> 0 THEN RAISE EXCEPTION 'La venta de toda la existencia no dejó 0'; END IF;
    PERFORM cerrarcaja(turno, 1, 0, 'Cierre de verificación');
    RAISE NOTICE 'Existencias en ventas correctas';
END $$;

-- Alertas, bodegas, traslados, precios e importación desde Excel (sección 12).
DO $$
DECLARE
    b1 int; b2 int; inv int; t int; n int; idp int; r record;
BEGIN
    b1 := guardarbodega(0, 'Verif Origen', 'A');
    b2 := guardarbodega(0, 'Verif Destino', 'B');
    BEGIN
        PERFORM guardarbodega(0, 'verif origen', '');
        RAISE EXCEPTION 'Se repitió la bodega';
    EXCEPTION WHEN raise_exception THEN
        IF SQLERRM NOT LIKE 'Ya existe la bodega%' THEN RAISE; END IF;
    END;
    -- Producto nuevo importado en la bodega de origen: 10 unidades, mínimo 12, vence en 15 días.
    SELECT * INTO r FROM importarinventario(1, json_build_array(json_build_object('fila', 2, 'codigo', 'VERIF1',
        'producto', 'Producto de verificación', 'categoria', (SELECT nombre FROM categorias WHERE estado ORDER BY id LIMIT 1),
        'unidad', (SELECT nombre FROM unidades ORDER BY id LIMIT 1), 'bodega', 'Verif Origen', 'existencia', '10',
        'minimo', '12', 'vencimiento', (current_date + 15)::text, 'precios', json_build_array('2.50', '2.00'))));
    IF r.accion <> 'Nuevo' THEN RAISE EXCEPTION 'Importación de producto nuevo: % %', r.accion, r.detalle; END IF;
    SELECT id INTO inv FROM inventario WHERE internalcod = 'VERIF1';
    IF (SELECT stock FROM inventario WHERE id = inv) <> 10 THEN RAISE EXCEPTION 'La importación no cargó la existencia'; END IF;
    IF (SELECT count(*) FROM movimientos WHERE idinventario = inv AND origen = 'Importación') <> 1 THEN
        RAISE EXCEPTION 'La importación no dejó el movimiento en el kárdex';
    END IF;
    SELECT * INTO r FROM importarinventario(1, json_build_array(json_build_object('fila', 2, 'codigo', 'verif1',
        'bodega', 'Verif Origen', 'existenciaNueva', '99', 'precios', json_build_array('2.50', '2.00'))));
    IF r.accion <> 'Sin cambios' THEN RAISE EXCEPTION 'Reimportar sin cambios: % %', r.accion, r.detalle; END IF;
    SELECT * INTO r FROM importarinventario(1, '[{"fila": 3, "codigo": "VERIF2", "producto": "x", "categoria": "No existe"}]');
    IF r.accion <> 'Error' OR r.detalle <> 'La categoría "No existe" no existe' THEN RAISE EXCEPTION 'Fila con error: %', r.detalle; END IF;
    -- Alertas.
    IF (SELECT string_agg(alerta, ',' ORDER BY prioridad) FROM obteneralertasinventario(30) WHERE codinv = inv) <> 'Por vencer,Bajo mínimo' THEN
        RAISE EXCEPTION 'Alertas del producto: %', (SELECT string_agg(alerta, ',') FROM obteneralertasinventario(30) WHERE codinv = inv);
    END IF;
    IF EXISTS (SELECT 1 FROM obteneralertasinventario(10) WHERE codinv = inv AND alerta = 'Por vencer') THEN
        RAISE EXCEPTION 'Con 10 días no debe estar por vencer';
    END IF;
    -- Traslados.
    BEGIN
        PERFORM registrartraslado(b1, b2, 1, '', json_build_array(json_build_object('idinv', inv, 'cant', 11)));
        RAISE EXCEPTION 'Se trasladó más de la existencia';
    EXCEPTION WHEN raise_exception THEN
        IF SQLERRM NOT LIKE '%no puede quedar negativa%' THEN RAISE; END IF;
    END;
    BEGIN
        PERFORM registrartraslado(b1, b1, 1, '', json_build_array(json_build_object('idinv', inv, 'cant', 1)));
        RAISE EXCEPTION 'Se trasladó a la misma bodega';
    EXCEPTION WHEN raise_exception THEN
        IF SQLERRM <> 'Elija bodegas de origen y destino distintas' THEN RAISE; END IF;
    END;
    t := registrartraslado(b1, b2, 1, 'Verificación', json_build_array(json_build_object('idinv', inv, 'cant', 4)));
    IF (SELECT stock FROM inventario WHERE id = inv) <> 6
       OR (SELECT stock FROM inventario WHERE internalcod = 'VERIF1' AND idbodega = b2) <> 4 THEN
        RAISE EXCEPTION 'El traslado no movió las existencias';
    END IF;
    IF (SELECT count(*) FROM precios p JOIN inventario i ON i.id = p.idinventario WHERE i.internalcod = 'VERIF1' AND i.idbodega = b2) <> 2 THEN
        RAISE EXCEPTION 'El producto creado en la bodega de destino no tiene sus precios';
    END IF;
    IF (SELECT productos || '/' || unidades FROM obtenertraslados() WHERE cod = t) <> '1/4.00' THEN RAISE EXCEPTION 'obtenertraslados'; END IF;
    PERFORM registrartraslado(b1, b2, 1, '', json_build_array(json_build_object('idinv', inv, 'cant', 1)));
    IF (SELECT count(*) FROM inventario WHERE internalcod = 'VERIF1' AND idbodega = b2) <> 1 THEN
        RAISE EXCEPTION 'El segundo traslado duplicó el producto en el destino';
    END IF;
    BEGIN
        PERFORM desactivarbodega(b2);
        RAISE EXCEPTION 'Se desactivó una bodega con existencias';
    EXCEPTION WHEN raise_exception THEN
        IF SQLERRM NOT LIKE 'La bodega todavía tiene existencias%' THEN RAISE; END IF;
    END;
    -- Precios.
    SELECT o.idprecio INTO idp FROM obtenerpreciosproductos() o WHERE o.codinv = inv ORDER BY o.idprecio LIMIT 1;
    n := actualizarprecios(1, json_build_array(json_build_object('idprecio', idp, 'precio', 2.75)), 'Verificación');
    IF n <> 1 OR (SELECT cantidad FROM precios WHERE id = idp) <> 2.75
       OR NOT EXISTS (SELECT 1 FROM historialprecios WHERE idprecio = idp AND anterior = 2.50 AND nuevo = 2.75) THEN
        RAISE EXCEPTION 'actualizarprecios no guardó el precio o el historial';
    END IF;
    BEGIN
        PERFORM actualizarprecios(1, json_build_array(json_build_object('idprecio', idp, 'precio', 0)), '');
        RAISE EXCEPTION 'Se aceptó un precio cero';
    EXCEPTION WHEN raise_exception THEN
        IF SQLERRM NOT LIKE 'El precio de % debe ser mayor que cero' THEN RAISE; END IF;
    END;
    IF (SELECT e.precios FROM obtenerinventarioexportar() e WHERE e.codinv = inv) <> ARRAY[2.75, 2.00]::numeric[] THEN
        RAISE EXCEPTION 'La exportación no trae los precios en orden';
    END IF;
    RAISE NOTICE 'Alertas, bodegas, traslados, precios e importación correctos';
END $$;

-- Reportes y kárdex, lotes (primero en vencer, primero en salir), devoluciones parciales y cajas.
DO $$
DECLARE
    inv int;
    prov int;
    uni int;
    turno int;
    v bigint;
    dev int;
    destino int;
    s numeric;
    txt text;
    r record;
BEGIN
    SELECT id, stock, idunidad INTO inv, s, uni FROM inventario WHERE internalcod = 'VERIF1' ORDER BY id LIMIT 1;
    SELECT min(id) INTO prov FROM proveedores;
    IF inv IS NULL OR prov IS NULL THEN RAISE EXCEPTION 'Faltan datos de prueba (VERIF1 o proveedor)'; END IF;
    -- Compras con lote y validaciones.
    PERFORM registrarcompra('VERIF-L1', '', 0, 1, prov, json_build_array(json_build_object(
        'idinv', inv, 'cant', 3, 'precio', 1, 'lote', 'LA', 'vence', current_date + 90)));
    PERFORM registrarcompra('VERIF-L2', '', 0, 1, prov, json_build_array(json_build_object(
        'idinv', inv, 'cant', 4, 'precio', 1, 'lote', 'lb', 'vence', current_date + 15)));
    BEGIN
        PERFORM registrarcompra('VERIF-L3', '', 0, 1, prov, json_build_array(json_build_object(
            'idinv', inv, 'cant', 1, 'precio', 1, 'lote', 'LC')));
        RAISE EXCEPTION 'Se aceptó un lote sin vencimiento';
    EXCEPTION WHEN raise_exception THEN
        IF SQLERRM NOT LIKE 'Escriba el lote y el vencimiento de %' THEN RAISE; END IF;
    END;
    BEGIN
        PERFORM registrarcompra('VERIF-L3', '', 0, 1, prov, json_build_array(json_build_object(
            'idinv', inv, 'cant', 1, 'precio', 1, 'lote', 'LC', 'vence', current_date - 1)));
        RAISE EXCEPTION 'Se aceptó un lote vencido';
    EXCEPTION WHEN raise_exception THEN
        IF SQLERRM NOT LIKE 'El lote LC de % ya está vencido%' THEN RAISE; END IF;
    END;
    BEGIN
        PERFORM registrarcompra('VERIF-L3', '', 0, 1, prov, json_build_array(json_build_object(
            'idinv', inv, 'cant', 1, 'precio', 1, 'lote', 'LB', 'vence', current_date + 40)));
        RAISE EXCEPTION 'Se aceptó otro vencimiento para el mismo lote';
    EXCEPTION WHEN raise_exception THEN
        IF SQLERRM NOT LIKE 'El lote LB de % ya está registrado con vencimiento%' THEN RAISE; END IF;
    END;
    IF (SELECT string_agg(numero || '=' || cantidad, ',' ORDER BY id) FROM lotes WHERE idinventario = inv) <> 'LA=3.00,lb=4.00' THEN
        RAISE EXCEPTION 'Lotes de la compra: %', (SELECT string_agg(numero || '=' || cantidad, ',') FROM lotes WHERE idinventario = inv);
    END IF;

    -- Venta: primero lo que no tiene lote, luego el lote que vence antes.
    turno := coalesce(turnoabierto(1), abrircaja(1, 1, 0));
    v := registrarventa(0, 1, (s + 2) * 2, 0, NULL, '', json_build_array(json_build_object(
        'idinv', inv, 'cant', s + 2, 'unidad', uni, 'precio', 2, 'imp', (s + 2) * 2, 'descpor', 0)),
        (s + 2) * 2, 0, '', 1, 1);
    SELECT string_agg(numero || '=' || cantidad, ',' ORDER BY id) INTO txt FROM lotes WHERE idinventario = inv;
    IF txt <> 'LA=3.00,lb=2.00' THEN RAISE EXCEPTION 'La venta no salió del lote que vence primero: %', txt; END IF;
    IF (SELECT fechavencimiento FROM inventario WHERE id = inv) <> current_date + 15 THEN
        RAISE EXCEPTION 'El vencimiento del producto no es el del lote más próximo';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM obteneralertasinventario(30) WHERE codinv = inv AND alerta = 'Por vencer'
                   AND producto LIKE '% - lote lb' AND existencia = 2) THEN
        RAISE EXCEPTION 'Falta la alerta por lote';
    END IF;

    -- Devolución parcial: vuelve al lote del que salió y el efectivo sale del turno.
    BEGIN
        PERFORM registrardevolucion(v, 1, 'x', json_build_array(json_build_object('idinv', inv, 'cant', s + 3)), 1);
        RAISE EXCEPTION 'Se devolvió más de lo vendido';
    EXCEPTION WHEN raise_exception THEN
        IF SQLERRM NOT LIKE 'De % se vendieron %' THEN RAISE; END IF;
    END;
    dev := registrardevolucion(v, 1, 'Verificación', json_build_array(json_build_object('idinv', inv, 'cant', 3)), 1);
    IF (SELECT total FROM devoluciones WHERE id = dev) <> 6.00 THEN RAISE EXCEPTION 'Total de la devolución'; END IF;
    SELECT string_agg(numero || '=' || cantidad, ',' ORDER BY id) INTO txt FROM lotes WHERE idinventario = inv;
    IF txt <> 'LA=3.00,lb=4.00' OR (SELECT stock FROM inventario WHERE id = inv) <> 8 THEN
        RAISE EXCEPTION 'La devolución no regresó al lote: % (existencia %)', txt, (SELECT stock FROM inventario WHERE id = inv);
    END IF;
    IF (SELECT disponible FROM obtenerdetalledevolucion(v)) <> s - 1 THEN RAISE EXCEPTION 'Disponible para devolver'; END IF;
    IF (SELECT devoluciones FROM resumencaja(ARRAY[turno])) < 6 THEN RAISE EXCEPTION 'La caja no descuenta la devolución'; END IF;
    BEGIN
        PERFORM anularventas(v);
        RAISE EXCEPTION 'Se anuló una venta con devoluciones';
    EXCEPTION WHEN raise_exception THEN
        IF SQLERRM NOT LIKE 'La venta tiene devoluciones parciales%' THEN RAISE; END IF;
    END;
    IF (SELECT estado || '/' || devuelto FROM reporteventas(current_date, current_date) WHERE codigo = v) <> 'Con devolución/6.00' THEN
        RAISE EXCEPTION 'El reporte de ventas no muestra la devolución';
    END IF;

    -- Traslado: los lotes viajan con el producto (1 sin lote y 1 del lote que vence primero).
    SELECT min(b.id) INTO destino FROM bodegas b
    WHERE coalesce(b.estado, true) AND b.id <> (SELECT idbodega FROM inventario WHERE id = inv);
    PERFORM registrartraslado((SELECT idbodega FROM inventario WHERE id = inv), destino, 1, '',
                              json_build_array(json_build_object('idinv', inv, 'cant', 2)));
    IF NOT EXISTS (SELECT 1 FROM lotes l JOIN inventario i ON i.id = l.idinventario
                   WHERE i.internalcod = 'VERIF1' AND i.idbodega = destino AND l.numero = 'lb' AND l.cantidad = 1) THEN
        RAISE EXCEPTION 'El lote no llegó a la bodega de destino';
    END IF;

    -- Anular la compra saca del lote que trajo.
    PERFORM anularcompra((SELECT id FROM compras WHERE nfactura = 'VERIF-L1'), 1, 'Verificación');
    IF (SELECT cantidad FROM lotes WHERE idinventario = inv AND numero = 'LA') <> 0 THEN
        RAISE EXCEPTION 'La anulación de la compra no salió de su lote';
    END IF;
    IF (SELECT count(*) FROM obtenerlotes(true) WHERE codinv = inv) <> 1 THEN RAISE EXCEPTION 'obtenerlotes'; END IF;
    IF NOT EXISTS (SELECT 1 FROM obtenermovimientoslote((SELECT id FROM lotes WHERE idinventario = inv AND numero = 'lb'))
                   WHERE origen = 'Devolución' AND entrada = 2) THEN
        RAISE EXCEPTION 'La trazabilidad del lote no muestra la devolución';
    END IF;

    -- Kárdex: incluye ventas y devoluciones, y el saldo final es la existencia.
    SELECT string_agg(DISTINCT tipo, ',' ORDER BY tipo) INTO txt FROM obtenerkardex(inv, current_date, current_date);
    IF txt NOT LIKE '%Compra%' OR txt NOT LIKE '%Devolución%' OR txt NOT LIKE '%Venta%' OR txt NOT LIKE '%Traslado%' THEN
        RAISE EXCEPTION 'Kárdex incompleto: %', txt;
    END IF;
    -- Última fila en el orden del kárdex (aquí todo ocurre en la misma transacción, con la misma hora).
    IF (SELECT k.saldo FROM (SELECT saldo, row_number() OVER () AS n FROM obtenerkardex(inv, current_date - 400, current_date)) k
        ORDER BY k.n DESC LIMIT 1) <> (SELECT stock FROM inventario WHERE id = inv) THEN
        RAISE EXCEPTION 'El saldo del kárdex no coincide con la existencia';
    END IF;
    IF (SELECT final FROM reportemovimientos(current_date, current_date, NULL) WHERE codinv = inv)
       <> (SELECT stock FROM inventario WHERE id = inv) THEN
        RAISE EXCEPTION 'Resumen de movimientos';
    END IF;
    PERFORM * FROM reportecompras(current_date - 30, current_date);
    PERFORM * FROM reportecortes(current_date - 30, current_date);
    PERFORM * FROM reportebodegas(NULL);
    PERFORM * FROM reporteprecios(NULL, NULL);
    PERFORM * FROM reporteclientes(current_date - 30, current_date);
    PERFORM * FROM reporteproveedores(current_date - 30, current_date);
    PERFORM * FROM reporteventasproducto(current_date - 30, current_date);
    IF (SELECT devuelto FROM reporteventasdia(current_date, current_date)) < 6 THEN RAISE EXCEPTION 'Ventas por día'; END IF;

    -- Importación desde Excel: con lotes, el vencimiento no se cambia a mano.
    PERFORM registrarcompra('VERIF-LZ', '', 0, 1, prov, json_build_array(json_build_object(
        'idinv', inv, 'cant', 1, 'precio', 1, 'lote', 'LZ', 'vence', current_date + 200)));
    SELECT * INTO r FROM importarinventario(1, json_build_array(json_build_object('fila', 5, 'codigo', 'VERIF1',
        'bodega', (SELECT b.nombre FROM bodegas b JOIN inventario i ON i.idbodega = b.id WHERE i.id = inv),
        'vencimiento', (current_date + 300)::text)));
    IF r.accion <> 'Error' OR r.detalle NOT LIKE 'El vencimiento de % se lleva por lotes%' THEN
        RAISE EXCEPTION 'Importar vencimiento de un producto con lotes: % %', r.accion, r.detalle;
    END IF;
    SELECT * INTO r FROM importarinventario(1, json_build_array(json_build_object('fila', 5, 'codigo', 'VERIF1',
        'bodega', (SELECT b.nombre FROM bodegas b JOIN inventario i ON i.idbodega = b.id WHERE i.id = inv),
        'vencimiento', (SELECT fechavencimiento FROM inventario WHERE id = inv)::text)));
    IF r.accion <> 'Sin cambios' THEN RAISE EXCEPTION 'Reimportar el vencimiento por lotes: % %', r.accion, r.detalle; END IF;

    -- Cajas y versión.
    PERFORM guardarcaja('Caja de verificación');
    BEGIN
        PERFORM guardarcaja('caja de verificación ');
        RAISE EXCEPTION 'Se aceptó una caja repetida';
    EXCEPTION WHEN raise_exception THEN
        IF SQLERRM NOT LIKE 'Ya existe una caja llamada%' THEN RAISE; END IF;
    END;
    IF (SELECT count(*) FROM estadocajas() e WHERE e.turno IS NOT NULL) < 1 THEN RAISE EXCEPTION 'estadocajas'; END IF;
    IF versionbd() <> '2026.13' THEN RAISE EXCEPTION 'versionbd'; END IF;
    RAISE NOTICE 'Reportes, kárdex, lotes, devoluciones y cajas correctos';
END $$;

-- 17. Código de barras, principio activo y sustitutos, recetas, ventas en espera, pedido sugerido,
--     resumen del día y reimpresión.
DO $$
DECLARE
    cat int := (SELECT min(id) FROM categorias);
    uni int := (SELECT min(id) FROM unidades);
    bod int := (SELECT min(id) FROM bodegas WHERE coalesce(estado, true));
    bod2 int;
    inv1 int; inv2 int; invt int;
    v bigint;
    r record;
    j json;
    det json;
    codesp int;
    pid int;
BEGIN
    inv1 := guardarproducto(json_build_object('nombre', 'Amoxicilina Verif 500 mg', 'principioactivo', 'Amoxicilina',
        'receta', true, 'codigobarras', ' 7400000000017 ', 'categoria', cat, 'unidad', uni, 'bodega', bod,
        'minimo', 2, 'maximo', 40, 'empleado', 1, 'imagen', '',
        'precios', json_build_array(json_build_object('cant', 2.50, 'tipo', 'Venta 1'), json_build_object('cant', 2.25, 'tipo', 'Venta 2'))));
    SELECT i.internalcod, i.codigobarras, a.principioactivo, a.requierereceta, i.stock INTO r
    FROM inventario i JOIN articulos a ON a.id = i.idarticulo WHERE i.id = inv1;
    IF r.internalcod !~ '^A[0-9]{4}$' OR r.codigobarras <> '7400000000017' OR r.principioactivo <> 'Amoxicilina'
       OR NOT r.requierereceta OR r.stock <> 0 THEN
        RAISE EXCEPTION 'guardarproducto (nuevo): %', r;
    END IF;
    IF (SELECT count(*) FROM precios WHERE idinventario = inv1) <> 2 THEN RAISE EXCEPTION 'Precios del producto nuevo'; END IF;
    inv2 := guardarproducto(json_build_object('nombre', 'Amoxil Verif', 'principioactivo', ' amoxicilina ', 'categoria', cat,
        'unidad', uni, 'bodega', bod, 'minimo', 5, 'maximo', 20, 'codigo', 'amx-verif',
        'precios', json_build_array(json_build_object('cant', 3))));
    IF (SELECT internalcod FROM inventario WHERE id = inv2) <> 'AMX-VERIF' THEN RAISE EXCEPTION 'Código interno indicado'; END IF;
    -- Rechazos: código de barras de otro producto, nombre repetido en la bodega, código de otro, precio en cero.
    BEGIN
        PERFORM guardarproducto(json_build_object('id', inv2, 'nombre', 'Amoxil Verif', 'codigobarras', '7400000000017',
            'categoria', cat, 'unidad', uni, 'bodega', bod, 'precios', json_build_array(json_build_object('cant', 3))));
        RAISE EXCEPTION 'Se aceptó un código de barras repetido';
    EXCEPTION WHEN raise_exception THEN
        IF SQLERRM NOT LIKE 'El código de barras 7400000000017 ya es de Amoxicilina Verif%' THEN RAISE; END IF;
    END;
    BEGIN
        PERFORM guardarproducto(json_build_object('nombre', 'amoxil  verif', 'categoria', cat, 'unidad', uni, 'bodega', bod,
            'precios', json_build_array(json_build_object('cant', 3))));
        RAISE EXCEPTION 'Se aceptó un producto repetido';
    EXCEPTION WHEN raise_exception THEN
        IF SQLERRM NOT LIKE 'Ya existe Amoxil Verif en la bodega%' THEN RAISE; END IF;
    END;
    BEGIN
        PERFORM guardarproducto(json_build_object('nombre', 'Otro Verif', 'codigo', 'AMX-VERIF', 'categoria', cat, 'unidad', uni,
            'bodega', bod, 'precios', json_build_array(json_build_object('cant', 3))));
        RAISE EXCEPTION 'Se aceptó un código interno de otro producto';
    EXCEPTION WHEN raise_exception THEN
        IF SQLERRM NOT LIKE 'El código AMX-VERIF ya es de Amoxil Verif%' THEN RAISE; END IF;
    END;
    BEGIN
        PERFORM guardarproducto(json_build_object('nombre', 'Otro Verif', 'categoria', cat, 'unidad', uni, 'bodega', bod,
            'precios', json_build_array(json_build_object('cant', 0))));
        RAISE EXCEPTION 'Se aceptó un precio en cero';
    EXCEPTION WHEN raise_exception THEN
        IF SQLERRM NOT LIKE 'El precio de venta debe ser mayor que cero%' THEN RAISE; END IF;
    END;
    -- Edición: el precio cambia con historial y se quita el código de barras de inv2 (estaba vacío).
    pid := (SELECT min(id) FROM precios WHERE idinventario = inv1);
    PERFORM guardarproducto(json_build_object('id', inv1, 'nombre', 'Amoxicilina Verif 500 mg', 'principioactivo', 'Amoxicilina',
        'receta', true, 'codigobarras', '7400000000017', 'categoria', cat, 'unidad', uni, 'bodega', bod, 'minimo', 2,
        'maximo', 40, 'empleado', 1, 'compatibles', json_build_array(inv2),
        'precios', json_build_array(json_build_object('id', pid, 'cant', 2.75), json_build_object('id', pid + 1, 'cant', 2.25))));
    IF (SELECT cantidad FROM precios WHERE id = pid) <> 2.75
       OR NOT EXISTS (SELECT 1 FROM historialprecios WHERE idprecio = pid AND anterior = 2.50 AND motivo = 'Edición del producto') THEN
        RAISE EXCEPTION 'Edición de precios';
    END IF;
    -- Búsqueda exacta por código de barras o código interno.
    IF (SELECT array_agg(codinv) FROM buscarcodigo('7400000000017')) <> ARRAY[inv1]
       OR (SELECT array_agg(codinv) FROM buscarcodigo(' amx-verif')) <> ARRAY[inv2] THEN
        RAISE EXCEPTION 'buscarcodigo';
    END IF;
    IF (SELECT pactivo FROM obtenerarticulo((SELECT idarticulo FROM inventario WHERE id = inv1))) <> 'Amoxicilina'
       OR (SELECT codbarras FROM obtenerinventario(inv1)) <> '7400000000017' THEN
        RAISE EXCEPTION 'obtenerarticulo / obtenerinventario';
    END IF;

    -- Existencias y sustitutos (mismo principio activo y compatibles; con existencia).
    PERFORM ajustarinventario(inv1, 10, 'Verificación', 1, 'Ajuste');
    IF EXISTS (SELECT 1 FROM obtenersustitutos(inv1)) THEN RAISE EXCEPTION 'Sustituto sin existencia'; END IF;
    PERFORM ajustarinventario(inv2, 3, 'Verificación', 1, 'Ajuste');
    SELECT * INTO r FROM obtenersustitutos(inv1);
    IF r.codinv <> inv2 OR r.motivo <> 'Compatible' THEN RAISE EXCEPTION 'Sustitutos de inv1: %', r; END IF;
    SELECT * INTO r FROM obtenersustitutos(inv2);
    IF r.codinv <> inv1 OR r.motivo <> 'Compatible' THEN RAISE EXCEPTION 'Sustitutos de inv2 (compatible inverso): %', r; END IF;
    PERFORM guardarproducto(json_build_object('id', inv1, 'nombre', 'Amoxicilina Verif 500 mg', 'principioactivo', 'Amoxicilina',
        'receta', true, 'codigobarras', '7400000000017', 'categoria', cat, 'unidad', uni, 'bodega', bod, 'minimo', 2,
        'maximo', 40, 'compatibles', '[]'::json, 'precios', json_build_array(json_build_object('id', pid, 'cant', 2.75))));
    SELECT * INTO r FROM obtenersustitutos(inv1);
    IF r.codinv <> inv2 OR r.motivo <> 'Mismo principio activo' THEN RAISE EXCEPTION 'Sustituto por principio activo: %', r; END IF;
    -- Traslado: el producto en la otra bodega conserva el código de barras y es sustituto.
    bod2 := guardarbodega(0, 'Bodega Verif Barras', 'Prueba');
    PERFORM registrartraslado(bod, bod2, 1, 'Verificación', json_build_array(json_build_object('idinv', inv1, 'cant', 2)));
    invt := (SELECT id FROM inventario WHERE idbodega = bod2 AND idarticulo = (SELECT idarticulo FROM inventario WHERE id = inv1));
    IF (SELECT codigobarras FROM inventario WHERE id = invt) IS DISTINCT FROM '7400000000017' THEN
        RAISE EXCEPTION 'El traslado no copió el código de barras';
    END IF;
    IF (SELECT count(*) FROM buscarcodigo('7400000000017')) <> 2 THEN RAISE EXCEPTION 'buscarcodigo en dos bodegas'; END IF;
    IF NOT EXISTS (SELECT 1 FROM obtenersustitutos(inv1) WHERE codinv = invt AND motivo = 'Mismo producto en otra bodega') THEN
        RAISE EXCEPTION 'Sustituto en otra bodega';
    END IF;
    BEGIN
        PERFORM guardarproducto(json_build_object('id', inv1, 'nombre', 'Amoxicilina Verif 500 mg', 'categoria', cat,
            'unidad', uni, 'bodega', bod2, 'precios', json_build_array(json_build_object('id', pid, 'cant', 2.75))));
        RAISE EXCEPTION 'Se cambió de bodega un producto con existencia';
    EXCEPTION WHEN raise_exception THEN
        IF SQLERRM NOT LIKE '%use Traslado entre Bodegas' THEN RAISE; END IF;
    END;

    -- Receta: obligatoria para el producto que la requiere; queda en el libro de recetas.
    IF turnoabierto(1) IS NULL THEN PERFORM abrircaja(1, 1, 0); END IF;
    det := json_build_array(json_build_object('idinv', inv1, 'cant', 1, 'unidad', uni, 'precio', 2.75, 'imp', 2.75, 'descpor', 0));
    BEGIN
        PERFORM registrarventa(0, 1, 2.75, 0, NULL, '', det, 2.75, 0, '', 1, 1);
        RAISE EXCEPTION 'Se vendió sin receta';
    EXCEPTION WHEN raise_exception THEN
        IF SQLERRM NOT LIKE 'Amoxicilina Verif 500 mg se vende con receta médica%' THEN RAISE; END IF;
    END;
    BEGIN
        PERFORM registrarventa(0, 1, 2.75, 0, NULL, '', det, 2.75, 0, '', 1, 1, json_build_object('medico', 'Dr. Pérez'));
        RAISE EXCEPTION 'Se aceptó una receta sin paciente';
    EXCEPTION WHEN raise_exception THEN
        IF SQLERRM NOT LIKE '%registre el médico y el paciente' THEN RAISE; END IF;
    END;
    v := registrarventa(0, 1, 2.75, 0, NULL, '', det, 2.75, 0, '', 1, 1,
        json_build_object('numero', 'R-77', 'medico', 'Dra. Ana Pérez', 'jvpm', '12345', 'paciente', 'Juan López',
                          'documento', '01234567-8', 'fecha', current_date::text));
    IF (SELECT medico FROM recetas WHERE idventa = v) <> 'Dra. Ana Pérez' THEN RAISE EXCEPTION 'Receta no guardada'; END IF;
    SELECT * INTO r FROM reporterecetas(current_date, current_date) WHERE documento LIKE '%' || (SELECT nfactura FROM ventas WHERE id = v);
    IF r.producto <> 'Amoxicilina Verif 500 mg' OR r.paciente <> 'Juan López' OR r.jvpm <> '12345' OR r.estado <> 'Vigente' THEN
        RAISE EXCEPTION 'reporterecetas: %', r;
    END IF;
    IF ultimaventa(1) <> v THEN RAISE EXCEPTION 'ultimaventa'; END IF;

    -- Ventas en espera.
    codesp := guardarventaespera(1, 1, 0, 1, 'Señora de azul', json_build_array(
        json_build_object('idinv', inv2, 'cant', 2, 'precio', 3, 'desc', 0)), 6);
    IF NOT EXISTS (SELECT 1 FROM obtenerventasespera(1) e WHERE e.cod = codesp AND e.productos = 1 AND e.total = 6
                   AND e.cliente = 'Consumidor final' AND e.nota = 'Señora de azul') THEN
        RAISE EXCEPTION 'obtenerventasespera';
    END IF;
    j := tomarventaespera(codesp);
    IF (j->'detalle'->0->>'idinv')::int <> inv2 OR j->>'nota' <> 'Señora de azul' THEN RAISE EXCEPTION 'tomarventaespera: %', j; END IF;
    BEGIN
        PERFORM tomarventaespera(codesp);
        RAISE EXCEPTION 'Se recuperó dos veces la misma venta en espera';
    EXCEPTION WHEN raise_exception THEN
        IF SQLERRM <> 'Esa venta en espera ya fue recuperada' THEN RAISE; END IF;
    END;
    BEGIN
        PERFORM guardarventaespera(1, 1, 0, 1, '', '[]', 0);
        RAISE EXCEPTION 'Se puso en espera una venta vacía';
    EXCEPTION WHEN raise_exception THEN
        IF SQLERRM NOT LIKE 'La venta no tiene productos%' THEN RAISE; END IF;
    END;

    -- Pedido sugerido: inv2 (3 de existencia, mínimo 5, máximo 20) se repone hasta el máximo.
    SELECT * INTO r FROM pedidosugerido(30, 15, bod) WHERE codinv = inv2;
    IF r.sugerido IS DISTINCT FROM 17 THEN RAISE EXCEPTION 'pedidosugerido inv2: %', r; END IF;
    IF EXISTS (SELECT 1 FROM pedidosugerido(30, 15, bod) WHERE codinv = inv1) THEN RAISE EXCEPTION 'pedidosugerido inv1'; END IF;
    -- Por ritmo de venta: 1 vendido en 30 días; para cubrir 300 días hacen falta 10 y hay 7.
    IF (SELECT sugerido FROM pedidosugerido(30, 300, bod) WHERE codinv = inv1) IS DISTINCT FROM 3 THEN
        RAISE EXCEPTION 'pedidosugerido por ritmo de venta: %', (SELECT row(p.*) FROM pedidosugerido(30, 300, bod) p WHERE codinv = inv1);
    END IF;

    -- Resumen del día.
    j := resumendia(1);
    IF (j->>'documentos')::int < 1 OR (j->>'recetas')::int < 1 OR json_array_length(j->'dias') <> 7
       OR j->'caja'->>'nombre' IS NULL OR j->'top' IS NULL OR j->'alertas' IS NULL THEN
        RAISE EXCEPTION 'resumendia: %', j;
    END IF;

    -- Excel: se exportan y se importan el código de barras, el principio activo y la receta.
    IF (SELECT codbarras FROM obtenerinventarioexportar() WHERE codinv = inv1) <> '7400000000017' THEN
        RAISE EXCEPTION 'Exportar código de barras';
    END IF;
    SELECT * INTO r FROM importarinventario(1, json_build_array(json_build_object('fila', 2, 'codigo', 'AMX-VERIF',
        'bodega', (SELECT nombre FROM bodegas WHERE id = bod), 'codigobarras', '7400000000024', 'principioactivo', 'Amoxicilina',
        'receta', 'Sí')));
    IF r.accion <> 'Actualizar' OR r.detalle NOT LIKE '%código de barras%' OR r.detalle NOT LIKE '%receta%' THEN
        RAISE EXCEPTION 'Importar datos de farmacia: % %', r.accion, r.detalle;
    END IF;
    IF NOT (SELECT requierereceta FROM articulos WHERE id = (SELECT idarticulo FROM inventario WHERE id = inv2)) THEN
        RAISE EXCEPTION 'Importar receta';
    END IF;
    SELECT * INTO r FROM importarinventario(1, json_build_array(json_build_object('fila', 3, 'codigo', 'AMX-VERIF',
        'bodega', (SELECT nombre FROM bodegas WHERE id = bod), 'codigobarras', '7400000000017')));
    IF r.accion <> 'Error' OR r.detalle NOT LIKE 'El código de barras % ya es de%' THEN
        RAISE EXCEPTION 'Importar código de barras repetido: % %', r.accion, r.detalle;
    END IF;
    RAISE NOTICE 'Código de barras, sustitutos, recetas, ventas en espera, pedido sugerido y resumen correctos';
END $$;
