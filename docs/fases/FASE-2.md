# Fase 2 — Catálogo farmacéutico, stock por sucursal y búsqueda rápida

## Backend
| Método | Ruta | Rol | Descripción |
|---|---|---|---|
| GET | `/api/productos?q=&categoriaId=&alerta=&pagina=&tamano=` | todos | Búsqueda multi‑término (nombre comercial, principio activo, concentración, forma, presentación, SKU, código de barras), sin acentos, con índice trigram. Prioriza coincidencia exacta de código y prefijos. |
| GET | `/api/productos/codigo/{codigo}` | todos | Coincidencia exacta código de barras / SKU (lector). |
| GET | `/api/productos/{id}` | todos | Ficha + lotes FEFO de la sucursal activa + existencias en todas las sucursales. Costos solo para ADMIN/ENCARGADO. |
| GET | `/api/productos/{id}/existencias` | todos | Solo cantidades por sucursal. |
| POST/PUT | `/api/productos[/{id}]` | ADMIN | Alta/edición del catálogo global (nace con existencia 0 en todas las sucursales). |
| GET | `/api/inventario/alertas` | todos | Conteo de agotados, stock bajo, por vencer (≤ `app.inventario.dias-alerta-vencimiento`, 90 por defecto) y lotes vencidos. |
| POST | `/api/inventario/lotes` | ADMIN, ENCARGADO | Recepción de mercadería: crea/incrementa lote y existencia con bloqueo de fila. |
| GET | `/api/categorias`, `/api/laboratorios` | todos | Catálogos auxiliares. |

Invariante: `inventario_sucursal.existencia = Σ lotes.cantidad` del producto en la sucursal; ambos se modifican
en la misma transacción.

## Frontend
- `/catalogo`: buscador con atajos (`/` o `F2` enfocar, `↑ ↓` navegar, `Enter` detalle, `Esc` limpiar,
  `PgUp/PgDn` paginar), chips de alerta que filtran, tabla con concentración/presentación, stock local
  (verde/ámbar/rojo) vs. otras sucursales, próximo vencimiento y badges Rx/Controlado.
- Estados `cargando` (esqueletos), `vacío` y `error` (con reintento).
- Panel lateral: ficha, barras de existencias por sucursal, lotes con días para vencer, recepción de lote.
- Diálogo de alta/edición de producto (solo ADMIN).
