-- =====================================================================
-- Ventas históricas DEMO (solo perfiles dev/test) para poblar los reportes.
-- 45 días anteriores a hoy, 3 sucursales, turnos cerrados con arqueo.
-- Las existencias actuales de lotes ya representan el stock remanente,
-- por eso estas ventas no descuentan inventario (detalle sin lote_id).
-- Determinista: setseed fija la secuencia aleatoria.
-- =====================================================================
DO $$
DECLARE
    zona        CONSTANT TEXT := 'America/El_Salvador';
    suc         RECORD;
    dia         DATE;
    v_turno    BIGINT;
    v_caja     BIGINT;
    v_cajero   BIGINT;
    v_venta    BIGINT;
    n_ventas    INT;
    n_lineas    INT;
    prod        RECORD;
    cant        INT;
    linea_total NUMERIC(12,2);
    v_total     NUMERIC(12,2);
    v_imp       NUMERIC(12,2);
    efectivo    NUMERIC(12,2);
    recibido    NUMERIC(12,2);
    r           DOUBLE PRECISION;
    corr        BIGINT;
    momento     TIMESTAMPTZ;
    v_dif  NUMERIC(12,2);
BEGIN
    PERFORM setseed(0.2026);

    FOR suc IN SELECT s.id, s.codigo,
                      CASE s.codigo WHEN 'CEN' THEN 1.0 WHEN 'ESC' THEN 1.35 ELSE 0.8 END AS factor
               FROM sucursales s ORDER BY s.id
    LOOP
        SELECT c.id INTO v_caja FROM cajas c WHERE c.sucursal_id = suc.id ORDER BY c.id LIMIT 1;
        SELECT u.id INTO v_cajero
        FROM usuarios u JOIN usuario_sucursal us ON us.usuario_id = u.id JOIN roles ro ON ro.id = u.rol_id
        WHERE us.sucursal_id = suc.id AND ro.codigo = 'CAJERO' ORDER BY u.id LIMIT 1;

        FOR dia IN SELECT generate_series(CURRENT_DATE - 45, CURRENT_DATE - 1, INTERVAL '1 day')::date
        LOOP
            INSERT INTO cajas_turnos (caja_id, sucursal_id, usuario_id, estado, monto_apertura, abierto_en)
            VALUES (v_caja, suc.id, v_cajero, 'CERRADO', 50.00, (dia + TIME '07:45') AT TIME ZONE zona)
            RETURNING id INTO v_turno;

            -- Más movimiento a fin de semana y tendencia creciente suave.
            n_ventas := GREATEST(4, round((10 + random() * 14
                        + CASE WHEN extract(isodow FROM dia) IN (6, 7) THEN 6 ELSE 0 END
                        + (45 - (CURRENT_DATE - dia)) * 0.12) * suc.factor)::int);

            FOR k IN 1..n_ventas LOOP
                momento := (dia + TIME '08:00' + (random() * INTERVAL '12 hours')) AT TIME ZONE zona;
                UPDATE correlativos SET siguiente = siguiente + 1
                WHERE sucursal_id = suc.id AND tipo_documento = 'TICKET'
                RETURNING siguiente - 1 INTO corr;

                INSERT INTO ventas (sucursal_id, turno_id, usuario_id, numero, tipo_documento, subtotal, impuesto,
                                    descuento, total, estado, clave_idempotencia, creado_en)
                VALUES (suc.id, v_turno, v_cajero, suc.codigo || '-T-' || lpad(corr::text, 8, '0'), 'TICKET',
                        0, 0, 0, 0, 'COMPLETADA', gen_random_uuid(), momento)
                RETURNING id INTO v_venta;

                v_total := 0;
                v_imp := 0;
                n_lineas := 1 + floor(random() * 3)::int;
                FOR prod IN
                    SELECT p.id, p.precio_venta, p.costo_referencia, p.impuesto_pct, p.requiere_receta
                    FROM productos p
                    -- Productos de uso frecuente pesan más (analgésicos, suero, antialérgicos).
                    ORDER BY random() * (CASE WHEN p.categoria_id IN (1, 3, 4) THEN 0.45 ELSE 1 END)
                    LIMIT n_lineas
                LOOP
                    cant := 1 + floor(random() * random() * 4)::int;
                    linea_total := prod.precio_venta * cant;
                    INSERT INTO detalle_venta (venta_id, producto_id, lote_id, cantidad, precio_unitario, descuento,
                                               impuesto, total, costo_unitario, numero_receta)
                    VALUES (v_venta, prod.id, NULL, cant, prod.precio_venta, 0,
                            round(linea_total - linea_total / (1 + prod.impuesto_pct / 100), 2),
                            linea_total, prod.costo_referencia,
                            CASE WHEN prod.requiere_receta THEN 'RX-H' || v_venta END);
                    v_total := v_total + linea_total;
                    v_imp := v_imp + round(linea_total - linea_total / (1 + prod.impuesto_pct / 100), 2);
                END LOOP;

                UPDATE ventas SET total = v_total, impuesto = v_imp, subtotal = v_total - v_imp WHERE id = v_venta;

                r := random();
                IF r < 0.62 THEN
                    recibido := CASE WHEN random() < 0.4 THEN v_total ELSE ceil(v_total / 5) * 5 END;
                    INSERT INTO pagos_venta (venta_id, metodo, monto, monto_recibido, cambio)
                    VALUES (v_venta, 'EFECTIVO', v_total, recibido, recibido - v_total);
                ELSIF r < 0.93 THEN
                    INSERT INTO pagos_venta (venta_id, metodo, monto, referencia)
                    VALUES (v_venta, 'TARJETA', v_total, 'AUT' || lpad((v_venta * 7919 % 1000000)::text, 6, '0'));
                ELSE
                    INSERT INTO pagos_venta (venta_id, metodo, monto, referencia)
                    VALUES (v_venta, 'TRANSFERENCIA', v_total, 'TRF' || v_venta);
                END IF;

                -- ~2 % de ventas anuladas por el encargado.
                IF random() < 0.02 THEN
                    UPDATE ventas SET estado = 'ANULADA', anulada_en = momento + INTERVAL '10 minutes',
                        motivo_anulacion = 'Error de digitación (demo)'
                    WHERE id = v_venta;
                END IF;
            END LOOP;

            -- Cierre con arqueo: mayoría cuadra; algunos con faltante/sobrante pequeño.
            SELECT 50 + COALESCE(SUM(p.monto), 0) INTO efectivo
            FROM pagos_venta p JOIN ventas v ON v.id = p.venta_id
            WHERE v.turno_id = v_turno AND v.estado = 'COMPLETADA' AND p.metodo = 'EFECTIVO';
            r := random();
            v_dif := CASE WHEN r < 0.80 THEN 0 WHEN r < 0.92 THEN -round((random() * 3)::numeric, 2)
                               ELSE round((random() * 1.5)::numeric, 2) END;
            UPDATE cajas_turnos
            SET cerrado_en = (dia + TIME '20:15') AT TIME ZONE zona, cerrado_por = v_cajero,
                efectivo_esperado = efectivo, efectivo_declarado = efectivo + v_dif, diferencia = v_dif,
                observaciones = CASE WHEN v_dif <> 0 THEN 'Diferencia de arqueo (demo)' END
            WHERE id = v_turno;
        END LOOP;
    END LOOP;
END $$;
