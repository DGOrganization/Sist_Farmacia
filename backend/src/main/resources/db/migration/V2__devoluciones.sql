-- =====================================================================
-- Fase 3 (ampliación): devoluciones parciales o totales con trazabilidad.
-- Una venta puede tener varias devoluciones; la suma devuelta por línea de
-- detalle nunca supera lo vendido. El producto apto vuelve a su lote de
-- origen; el no apto se registra como merma (no reingresa al inventario).
-- =====================================================================
CREATE TABLE devoluciones (
    id                BIGSERIAL PRIMARY KEY,
    venta_id          BIGINT        NOT NULL REFERENCES ventas (id),
    sucursal_id       BIGINT        NOT NULL REFERENCES sucursales (id),
    turno_id          BIGINT        REFERENCES cajas_turnos (id),   -- turno que entregó el efectivo (si aplica)
    usuario_id        BIGINT        NOT NULL REFERENCES usuarios (id),
    numero            VARCHAR(30)   NOT NULL,
    motivo            VARCHAR(250)  NOT NULL,
    metodo_reembolso  VARCHAR(15)   NOT NULL CHECK (metodo_reembolso IN ('EFECTIVO', 'TARJETA', 'TRANSFERENCIA')),
    referencia        VARCHAR(60),
    total             NUMERIC(12,2) NOT NULL CHECK (total > 0),
    impuesto          NUMERIC(12,2) NOT NULL,
    creado_en         TIMESTAMPTZ   NOT NULL DEFAULT now(),
    UNIQUE (sucursal_id, numero)
);
CREATE INDEX ix_devoluciones_venta ON devoluciones (venta_id);
CREATE INDEX ix_devoluciones_sucursal_fecha ON devoluciones (sucursal_id, creado_en);

CREATE TABLE detalle_devolucion (
    id                BIGSERIAL PRIMARY KEY,
    devolucion_id     BIGINT        NOT NULL REFERENCES devoluciones (id) ON DELETE CASCADE,
    detalle_venta_id  BIGINT        NOT NULL REFERENCES detalle_venta (id),
    producto_id       BIGINT        NOT NULL REFERENCES productos (id),
    lote_id           BIGINT        REFERENCES lotes (id),
    cantidad          INTEGER       NOT NULL CHECK (cantidad > 0),
    total             NUMERIC(12,2) NOT NULL,
    impuesto          NUMERIC(12,2) NOT NULL,
    costo_unitario    NUMERIC(12,4) NOT NULL DEFAULT 0,
    reintegrado       BOOLEAN       NOT NULL           -- TRUE: volvió al lote; FALSE: merma
);
CREATE INDEX ix_detalle_devolucion_detalle ON detalle_devolucion (detalle_venta_id);

-- Vínculo trazable entre el egreso de caja y la devolución que lo originó.
ALTER TABLE movimientos_caja ADD COLUMN devolucion_id BIGINT REFERENCES devoluciones (id);

INSERT INTO correlativos (sucursal_id, tipo_documento, siguiente)
SELECT id, 'DEVOLUCION', 1 FROM sucursales
ON CONFLICT DO NOTHING;
