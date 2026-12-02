# Fase 1 — Fundamentos, BD multisucursal y sistema de diseño

## Backend (`backend/`)
- Spring Boot 3.5 · Java 21 · PostgreSQL · Flyway · Spring Security (JWT HS256, stateless).
- `db/migration/V1__esquema_multisucursal.sql`: sucursales, roles, usuarios, usuario_sucursal,
  categorías, laboratorios, productos (búsqueda por trigramas), inventario_sucursal, lotes,
  cajas, cajas_turnos, movimientos_caja, correlativos, ventas, detalle_venta, pagos_venta,
  transferencias_sucursal (+ detalle y lotes), auditoría.
- `db/seed/V1_1__datos_demo.sql` (solo perfiles `dev`/`test`): 3 sucursales, 7 usuarios, 32 productos,
  lotes con vencimientos relativos a la fecha actual.
- Alcance por sucursal: cabecera `X-Sucursal-Id` → `ContextoSucursal` validado **en BD** en cada petición
  (`AccesoSucursalService`); ADMIN opera en todas, el resto solo en sus sucursales asignadas.
- Endpoints: `POST /api/auth/login`, `GET /api/auth/me`, `GET /api/sucursales`, `GET /actuator/health`.
- Errores uniformes RFC 9457 (`ProblemDetail` + `codigo`).

## Frontend (`frontend/`)
- Angular 20 standalone, zoneless, Signals, SCSS.
- Tema claro/oscuro: `ThemeService` aplica `data-theme` en `<html>` y lo persiste; script en
  `index.html` evita parpadeo. Sin preferencia guardada, sigue al sistema operativo.
- Tokens en `src/styles/_tokens.scss`: verde azulado clínico, neutros de baja fatiga, semántica
  verde/ámbar/rojo; todos los pares texto/fondo ≥ 4.5:1 (WCAG AA).
- Tipografía Inter (UI) + Plus Jakarta Sans (títulos), `.num` → `font-variant-numeric: tabular-nums`.
- Iconos Lucide con un único componente `<app-icon>` (tamaño y trazo uniformes).
- Login, shell con menú por rol, selector/indicador de sucursal activa, interceptor JWT + sucursal.

## Usuarios demo (contraseña `Farmacia123!`)
| Usuario | Rol | Sucursales |
|---|---|---|
| admin | ADMIN | todas |
| encargado.centro / encargado.escalon | ENCARGADO | CEN / ESC |
| cajero.centro / cajero.escalon / cajero.santaana | CAJERO | CEN / ESC / SAN |
| cajero.volante | CAJERO | CEN y ESC |
