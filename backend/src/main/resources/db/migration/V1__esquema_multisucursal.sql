-- =====================================================================
-- Farmacia POS multisucursal - Esquema base (Fase 1)
-- PostgreSQL 14+
-- Convenciones:
--   * Montos en numeric(12,2) (USD); costos en numeric(12,4).
--   * Precios de venta INCLUYEN impuesto (IVA), como se exhiben al público.
--   * Toda tabla operativa lleva sucursal_id para aislar datos por sucursal.
-- =====================================================================

CREATE EXTENSION IF NOT EXISTS pg_trgm;
CREATE EXTENSION IF NOT EXISTS unaccent;

-- ---------------------------------------------------------------------
-- Organización y seguridad
-- ---------------------------------------------------------------------
CREATE TABLE sucursales (
    id           BIGSERIAL PRIMARY KEY,
    codigo       VARCHAR(10)  NOT NULL UNIQUE,
    nombre       VARCHAR(120) NOT NULL,
    direccion    VARCHAR(250),
    telefono     VARCHAR(30),
    activa       BOOLEAN      NOT NULL DEFAULT TRUE,
    creado_en    TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE roles (
    id      SMALLSERIAL PRIMARY KEY,
    codigo  VARCHAR(30)  NOT NULL UNIQUE
            CHECK (codigo IN ('ADMIN', 'ENCARGADO', 'CAJERO')),
    nombre  VARCHAR(80)  NOT NULL
);

CREATE TABLE usuarios (
    id               BIGSERIAL PRIMARY KEY,
    username         VARCHAR(60)  NOT NULL UNIQUE,
    nombre_completo  VARCHAR(150) NOT NULL,
    password_hash    VARCHAR(100) NOT NULL,
    rol_id           SMALLINT     NOT NULL REFERENCES roles (id),
    activo           BOOLEAN      NOT NULL DEFAULT TRUE,
    ultimo_acceso    TIMESTAMPTZ,
    creado_en        TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- Sucursales en las que un usuario puede operar (ADMIN opera en todas).
CREATE TABLE usuario_sucursal (
    usuario_id   BIGINT NOT NULL REFERENCES usuarios (id) ON DELETE CASCADE,
    sucursal_id  BIGINT NOT NULL REFERENCES sucursales (id),
    PRIMARY KEY (usuario_id, sucursal_id)
);

-- ---------------------------------------------------------------------
-- Catálogo farmacéutico (global a la cadena)
-- ---------------------------------------------------------------------
CREATE TABLE categorias (
    id      BIGSERIAL PRIMARY KEY,
    nombre  VARCHAR(80) NOT NULL UNIQUE
);

CREATE TABLE laboratorios (
    id      BIGSERIAL PRIMARY KEY,
    nombre  VARCHAR(120) NOT NULL UNIQUE
);

CREATE TABLE productos (
    id                  BIGSERIAL PRIMARY KEY,
    sku                 VARCHAR(30)   NOT NULL UNIQUE,
    codigo_barras       VARCHAR(30)   UNIQUE,
    nombre_comercial    VARCHAR(150)  NOT NULL,
    principio_activo    VARCHAR(150),
    concentracion       VARCHAR(60),
    forma_farmaceutica  VARCHAR(60),
    presentacion        VARCHAR(120),
    categoria_id        BIGINT        REFERENCES categorias (id),
    laboratorio_id      BIGINT        REFERENCES laboratorios (id),
    precio_venta        NUMERIC(12,2) NOT NULL CHECK (precio_venta >= 0),
    costo_referencia    NUMERIC(12,4) NOT NULL DEFAULT 0 CHECK (costo_referencia >= 0),
    impuesto_pct        NUMERIC(5,2)  NOT NULL DEFAULT 13.00 CHECK (impuesto_pct >= 0),
    requiere_receta     BOOLEAN       NOT NULL DEFAULT FALSE,
    controlado          BOOLEAN       NOT NULL DEFAULT FALSE,
    stock_minimo        INTEGER       NOT NULL DEFAULT 10 CHECK (stock_minimo >= 0),
    activo              BOOLEAN       NOT NULL DEFAULT TRUE,
    texto_busqueda      TEXT          NOT NULL DEFAULT '',
    creado_en           TIMESTAMPTZ   NOT NULL DEFAULT now(),
    actualizado_en      TIMESTAMPTZ   NOT NULL DEFAULT now()
);

-- Texto normalizado (minúsculas, sin acentos) para búsqueda rápida con trigramas.
CREATE OR REPLACE FUNCTION fn_productos_texto_busqueda() RETURNS trigger AS $$
BEGIN
    NEW.texto_busqueda := lower(unaccent(concat_ws(' ',
        NEW.nombre_comercial, NEW.principio_activo, NEW.concentracion,
        NEW.forma_farmaceutica, NEW.presentacion, NEW.sku, NEW.codigo_barras)));
    NEW.actualizado_en := now();
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_productos_texto_busqueda
    BEFORE INSERT OR UPDATE ON productos
    FOR EACH ROW EXECUTE FUNCTION fn_productos_texto_busqueda();

CREATE INDEX ix_productos_busqueda_trgm ON productos USING gin (texto_busqueda gin_trgm_ops);
CREATE INDEX ix_productos_categoria ON productos (categoria_id);

-- ---------------------------------------------------------------------
-- Inventario por sucursal y lotes
-- ---------------------------------------------------------------------
CREATE TABLE inventario_sucursal (
    id              BIGSERIAL PRIMARY KEY,
    sucursal_id     BIGINT      NOT NULL REFERENCES sucursales (id),
    producto_id     BIGINT      NOT NULL REFERENCES productos (id),
    existencia      INTEGER     NOT NULL DEFAULT 0 CHECK (existencia >= 0),
    stock_minimo    INTEGER     CHECK (stock_minimo >= 0),   -- NULL = usar el del producto
    ubicacion       VARCHAR(40),
    actualizado_en  TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (sucursal_id, producto_id)
);
CREATE INDEX ix_inventario_producto ON inventario_sucursal (producto_id);

CREATE TABLE lotes (
    id                 BIGSERIAL PRIMARY KEY,
    sucursal_id        BIGINT        NOT NULL REFERENCES sucursales (id),
    producto_id        BIGINT        NOT NULL REFERENCES productos (id),
    numero_lote        VARCHAR(40)   NOT NULL,
    fecha_vencimiento  DATE          NOT NULL,
    cantidad           INTEGER       NOT NULL CHECK (cantidad >= 0),
    costo_unitario     NUMERIC(12,4) NOT NULL DEFAULT 0 CHECK (costo_unitario >= 0),
    creado_en          TIMESTAMPTZ   NOT NULL DEFAULT now(),
    UNIQUE (sucursal_id, producto_id, numero_lote)
);
-- Índice para asignación FEFO (primero en vencer, primero en salir).
CREATE INDEX ix_lotes_fefo ON lotes (sucursal_id, producto_id, fecha_vencimiento) WHERE cantidad > 0;

-- ---------------------------------------------------------------------
-- Cajas y turnos
-- ---------------------------------------------------------------------
CREATE TABLE cajas (
    id           BIGSERIAL PRIMARY KEY,
    sucursal_id  BIGINT      NOT NULL REFERENCES sucursales (id),
    nombre       VARCHAR(60) NOT NULL,
    activa       BOOLEAN     NOT NULL DEFAULT TRUE,
    UNIQUE (sucursal_id, nombre)
);

CREATE TABLE cajas_turnos (
    id                  BIGSERIAL PRIMARY KEY,
    caja_id             BIGINT        NOT NULL REFERENCES cajas (id),
    sucursal_id         BIGINT        NOT NULL REFERENCES sucursales (id),
    usuario_id          BIGINT        NOT NULL REFERENCES usuarios (id),
    estado              VARCHAR(10)   NOT NULL DEFAULT 'ABIERTO' CHECK (estado IN ('ABIERTO', 'CERRADO')),
    monto_apertura      NUMERIC(12,2) NOT NULL CHECK (monto_apertura >= 0),
    abierto_en          TIMESTAMPTZ   NOT NULL DEFAULT now(),
    cerrado_en          TIMESTAMPTZ,
    cerrado_por         BIGINT        REFERENCES usuarios (id),
    efectivo_esperado   NUMERIC(12,2),
    efectivo_declarado  NUMERIC(12,2),
    diferencia          NUMERIC(12,2),
    observaciones       VARCHAR(500)
);
-- Una caja sólo puede tener un turno abierto, y un usuario sólo un turno abierto.
CREATE UNIQUE INDEX ux_turno_abierto_caja    ON cajas_turnos (caja_id)    WHERE estado = 'ABIERTO';
CREATE UNIQUE INDEX ux_turno_abierto_usuario ON cajas_turnos (usuario_id) WHERE estado = 'ABIERTO';
CREATE INDEX ix_turnos_sucursal_fecha ON cajas_turnos (sucursal_id, abierto_en);

CREATE TABLE movimientos_caja (
    id          BIGSERIAL PRIMARY KEY,
    turno_id    BIGINT        NOT NULL REFERENCES cajas_turnos (id),
    tipo        VARCHAR(10)   NOT NULL CHECK (tipo IN ('INGRESO', 'EGRESO')),
    monto       NUMERIC(12,2) NOT NULL CHECK (monto > 0),
    motivo      VARCHAR(250)  NOT NULL,
    usuario_id  BIGINT        NOT NULL REFERENCES usuarios (id),
    creado_en   TIMESTAMPTZ   NOT NULL DEFAULT now()
);

-- ---------------------------------------------------------------------
-- Ventas
-- ---------------------------------------------------------------------
-- Correlativos de documentos por sucursal (se bloquea la fila al emitir).
CREATE TABLE correlativos (
    sucursal_id     BIGINT      NOT NULL REFERENCES sucursales (id),
    tipo_documento  VARCHAR(20) NOT NULL,
    siguiente       BIGINT      NOT NULL DEFAULT 1,
    PRIMARY KEY (sucursal_id, tipo_documento)
);

CREATE TABLE ventas (
    id                  BIGSERIAL PRIMARY KEY,
    sucursal_id         BIGINT        NOT NULL REFERENCES sucursales (id),
    turno_id            BIGINT        NOT NULL REFERENCES cajas_turnos (id),
    usuario_id          BIGINT        NOT NULL REFERENCES usuarios (id),
    numero              VARCHAR(30)   NOT NULL,
    tipo_documento      VARCHAR(20)   NOT NULL DEFAULT 'TICKET'
                        CHECK (tipo_documento IN ('TICKET', 'FACTURA', 'CREDITO_FISCAL')),
    cliente_nombre      VARCHAR(150),
    cliente_documento   VARCHAR(30),
    subtotal            NUMERIC(12,2) NOT NULL,   -- sin impuesto
    impuesto            NUMERIC(12,2) NOT NULL,
    descuento           NUMERIC(12,2) NOT NULL DEFAULT 0,
    total               NUMERIC(12,2) NOT NULL CHECK (total >= 0),
    estado              VARCHAR(12)   NOT NULL DEFAULT 'COMPLETADA' CHECK (estado IN ('COMPLETADA', 'ANULADA')),
    clave_idempotencia  UUID          NOT NULL UNIQUE,
    anulada_por         BIGINT        REFERENCES usuarios (id),
    anulada_en          TIMESTAMPTZ,
    motivo_anulacion    VARCHAR(250),
    creado_en           TIMESTAMPTZ   NOT NULL DEFAULT now(),
    UNIQUE (sucursal_id, tipo_documento, numero)
);
CREATE INDEX ix_ventas_sucursal_fecha ON ventas (sucursal_id, creado_en);
CREATE INDEX ix_ventas_turno ON ventas (turno_id);

CREATE TABLE detalle_venta (
    id               BIGSERIAL PRIMARY KEY,
    venta_id         BIGINT        NOT NULL REFERENCES ventas (id) ON DELETE CASCADE,
    producto_id      BIGINT        NOT NULL REFERENCES productos (id),
    lote_id          BIGINT        REFERENCES lotes (id),
    cantidad         INTEGER       NOT NULL CHECK (cantidad > 0),
    precio_unitario  NUMERIC(12,2) NOT NULL,   -- con impuesto
    descuento        NUMERIC(12,2) NOT NULL DEFAULT 0,
    impuesto         NUMERIC(12,2) NOT NULL,
    total            NUMERIC(12,2) NOT NULL,   -- con impuesto, neto de descuento
    costo_unitario   NUMERIC(12,4) NOT NULL DEFAULT 0,
    numero_receta    VARCHAR(40)
);
CREATE INDEX ix_detalle_venta_venta ON detalle_venta (venta_id);
CREATE INDEX ix_detalle_venta_producto ON detalle_venta (producto_id);

CREATE TABLE pagos_venta (
    id              BIGSERIAL PRIMARY KEY,
    venta_id        BIGINT        NOT NULL REFERENCES ventas (id) ON DELETE CASCADE,
    metodo          VARCHAR(15)   NOT NULL CHECK (metodo IN ('EFECTIVO', 'TARJETA', 'TRANSFERENCIA')),
    monto           NUMERIC(12,2) NOT NULL CHECK (monto > 0),   -- monto aplicado a la venta
    monto_recibido  NUMERIC(12,2),                               -- efectivo entregado por el cliente
    cambio          NUMERIC(12,2) NOT NULL DEFAULT 0,
    referencia      VARCHAR(60)
);
CREATE INDEX ix_pagos_venta_venta ON pagos_venta (venta_id);

-- ---------------------------------------------------------------------
-- Transferencias entre sucursales
-- ---------------------------------------------------------------------
CREATE TABLE transferencias_sucursal (
    id                   BIGSERIAL PRIMARY KEY,
    numero               VARCHAR(30)  NOT NULL UNIQUE,
    sucursal_origen_id   BIGINT       NOT NULL REFERENCES sucursales (id),
    sucursal_destino_id  BIGINT       NOT NULL REFERENCES sucursales (id),
    estado               VARCHAR(12)  NOT NULL DEFAULT 'SOLICITADA'
                         CHECK (estado IN ('SOLICITADA', 'ENVIADA', 'RECIBIDA', 'CANCELADA')),
    observaciones        VARCHAR(500),
    solicitado_por       BIGINT       NOT NULL REFERENCES usuarios (id),
    solicitado_en        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    enviado_por          BIGINT       REFERENCES usuarios (id),
    enviado_en           TIMESTAMPTZ,
    recibido_por         BIGINT       REFERENCES usuarios (id),
    recibido_en          TIMESTAMPTZ,
    cancelado_por        BIGINT       REFERENCES usuarios (id),
    cancelado_en         TIMESTAMPTZ,
    CHECK (sucursal_origen_id <> sucursal_destino_id)
);
CREATE INDEX ix_transf_origen ON transferencias_sucursal (sucursal_origen_id, estado);
CREATE INDEX ix_transf_destino ON transferencias_sucursal (sucursal_destino_id, estado);

CREATE TABLE detalle_transferencia (
    id                   BIGSERIAL PRIMARY KEY,
    transferencia_id     BIGINT  NOT NULL REFERENCES transferencias_sucursal (id) ON DELETE CASCADE,
    producto_id          BIGINT  NOT NULL REFERENCES productos (id),
    cantidad_solicitada  INTEGER NOT NULL CHECK (cantidad_solicitada > 0),
    cantidad_enviada     INTEGER CHECK (cantidad_enviada >= 0),
    UNIQUE (transferencia_id, producto_id)
);

-- Lotes que viajan en una transferencia (conservan número y vencimiento).
CREATE TABLE detalle_transferencia_lote (
    id                 BIGSERIAL PRIMARY KEY,
    detalle_id         BIGINT        NOT NULL REFERENCES detalle_transferencia (id) ON DELETE CASCADE,
    lote_origen_id     BIGINT        NOT NULL REFERENCES lotes (id),
    numero_lote        VARCHAR(40)   NOT NULL,
    fecha_vencimiento  DATE          NOT NULL,
    cantidad           INTEGER       NOT NULL CHECK (cantidad > 0),
    costo_unitario     NUMERIC(12,4) NOT NULL DEFAULT 0
);

-- ---------------------------------------------------------------------
-- Auditoría
-- ---------------------------------------------------------------------
CREATE TABLE auditoria (
    id           BIGSERIAL PRIMARY KEY,
    usuario_id   BIGINT       REFERENCES usuarios (id),
    username     VARCHAR(60),
    sucursal_id  BIGINT       REFERENCES sucursales (id),
    accion       VARCHAR(60)  NOT NULL,
    entidad      VARCHAR(60),
    entidad_id   BIGINT,
    detalle      JSONB,
    ip           VARCHAR(45),
    creado_en    TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX ix_auditoria_fecha ON auditoria (creado_en);
CREATE INDEX ix_auditoria_entidad ON auditoria (entidad, entidad_id);

-- ---------------------------------------------------------------------
-- Datos de referencia obligatorios (no son datos demo)
-- ---------------------------------------------------------------------
INSERT INTO roles (codigo, nombre) VALUES
    ('ADMIN',     'Administrador / Gerente'),
    ('ENCARGADO', 'Encargado de sucursal'),
    ('CAJERO',    'Cajero / Dependiente');
