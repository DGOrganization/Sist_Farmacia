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
