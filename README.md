# Farmacia POS — Multisucursal

Punto de venta, inventario por sucursal con lotes/vencimientos, cajas, transferencias y reportes
para una cadena de farmacias.

> El código de escritorio original (Java Swing, `src/`, `nbproject/`, `lib/`) se conserva sin cambios.
> La nueva solución vive en `backend/` y `frontend/`.

| Capa | Tecnología |
|---|---|
| Backend | Java 21 · Spring Boot 3.5 · Spring Security (JWT HS256) · JdbcClient · Flyway |
| Base de datos | PostgreSQL 14+ (extensiones `pg_trgm`, `unaccent`; `pgcrypto` solo para datos demo) |
| Frontend | Angular 20 standalone · zoneless · Signals · SCSS · Lucide · Inter + Plus Jakarta Sans |

## Puesta en marcha (desarrollo)
```bash
# 1. Base de datos
createuser -P farmacia            # contraseña: farmacia
createdb -O farmacia farmacia
createdb -O farmacia farmacia_test   # para las pruebas

# 2. Backend (perfil dev: aplica migraciones + datos demo)
cd backend
mvn spring-boot:run                  # http://localhost:8080
mvn test                             # 35 pruebas de integración contra PostgreSQL real

# 3. Frontend
cd frontend
npm ci
npm start                            # http://localhost:4200 (proxy /api -> :8080)
```
Usuarios demo (contraseña `Farmacia123!`): `admin`, `encargado.centro`, `encargado.escalon`,
`cajero.centro`, `cajero.escalon`, `cajero.santaana`, `cajero.volante` (CEN y ESC).

## Verificaciones automáticas (GitHub Actions)
`.github/workflows/ci.yml` corre en cada push (`main`, `master`, `fase-*`, `claude/**`) y en cada pull request
hacia `master`/`main`:
- **Backend**: `mvn clean verify` con un servicio PostgreSQL 16 (35 pruebas de integración).
- **Frontend**: `npm ci` + `npm run build` (compilación de producción con presupuestos de tamaño).

Variables de producción: `DB_URL`, `DB_USER`, `DB_PASSWORD`, `JWT_SECRET` (≥ 32 bytes aleatorios),
`CORS_ORIGINS`, `SPRING_PROFILES_ACTIVE=prod` (sin datos demo).

## Seguridad y alcance por sucursal
- Roles: **ADMIN** (toda la cadena), **ENCARGADO** (sus sucursales: anula, recibe/envía transferencias,
  reportes, recepción de lotes), **CAJERO** (vende, abre/cierra su turno, consulta).
- Cada petición operativa lleva `X-Sucursal-Id`; el backend valida **en base de datos** que el usuario
  tenga acceso (no confía en el token ni en el frontend). El frontend muestra siempre la sucursal activa.
- Auditoría transaccional de login, ventas, anulaciones, lotes, turnos y transferencias.

## Fases
| Fase | Rama | Documento |
|---|---|---|
| 1 | `fase-1-base-datos-y-tema` | [docs/fases/FASE-1.md](docs/fases/FASE-1.md) |
| 2 | `fase-2-catalogo-e-inventario-sucursales` | [docs/fases/FASE-2.md](docs/fases/FASE-2.md) |
| 3 | `fase-3-pos-y-transacciones-venta` | [docs/fases/FASE-3.md](docs/fases/FASE-3.md) |
| 4 | `fase-4-cajas-y-transferencias` | [docs/fases/FASE-4.md](docs/fases/FASE-4.md) |
| 5 | `fase-5-reportes-y-control-ventas` | [docs/fases/FASE-5.md](docs/fases/FASE-5.md) |

Unificación en `main`: [docs/GIT_UNIFICACION.md](docs/GIT_UNIFICACION.md).
