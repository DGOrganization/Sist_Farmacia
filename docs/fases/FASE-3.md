# Fase 3 — Punto de venta (POS) y transacciones atómicas de venta

## Backend
| Método | Ruta | Rol | Descripción |
|---|---|---|---|
| GET | `/api/cajas` | todos | Cajas de la sucursal activa y quién las ocupa. |
| GET | `/api/cajas/turno-actual` | todos | Turno abierto del usuario (204 si no hay). |
| POST | `/api/cajas/turnos` | todos | Apertura de turno con fondo inicial (una caja ↔ un turno abierto; un usuario ↔ un turno abierto, garantizado por índices únicos parciales). |
| POST | `/api/ventas` | todos | Registro atómico de venta. |
| GET | `/api/ventas?fecha=&turnoId=` | todos | Ventas del día (el cajero solo ve las suyas). |
| GET | `/api/ventas/{id}` | todos | Comprobante completo con lotes vendidos. |
| POST | `/api/ventas/{id}/anular` | ADMIN, ENCARGADO | Anulación con motivo; devuelve stock a los lotes de origen. Solo con el turno abierto. |

### `VentaService.registrar` — una sola transacción
1. **Idempotencia** por `claveIdempotencia` (UUID generado por el POS al abrir el cobro): un reintento devuelve la misma venta.
2. **Turno abierto** del cajero en la sucursal (`FOR SHARE`, impide cerrar caja a mitad de una venta).
3. **Bloqueo de inventario** `FOR UPDATE` ordenado por `producto_id` (evita deadlocks entre cajas).
4. Validaciones: producto activo, **receta obligatoria**, descuento ≤ `app.ventas.descuento-max-pct`, stock suficiente.
5. **FEFO**: consume primero el lote que vence antes; los lotes vencidos nunca se venden.
6. Montos por línea en `BigDecimal` HALF_UP (precio con IVA incluido); el reparto entre lotes cuadra al centavo.
7. **Pagos mixtos**: tarjeta/transferencia ≤ total; el efectivo cubre el resto y se calcula el cambio.
8. **Correlativo** por sucursal y tipo de documento (`CEN-T-00000001`) con bloqueo de fila.
9. Inserta venta, detalle (por lote), pagos; descuenta lotes e inventario; registra auditoría.

Pruebas de integración (`VentaIntegracionTest`, PostgreSQL real): FEFO con lote vencido, idempotencia,
rollback total por stock insuficiente, receta, pago insuficiente, anulación y **dos ventas concurrentes
sobre las últimas 3 unidades** (una 201, otra 409, stock final 1).

## Frontend
- `/pos`: apertura de turno si no hay; búsqueda/escaneo (Enter con código exacto → lector), resultados con
  stock y aviso de disponibilidad en otras sucursales, carrito con stepper, captura de receta, totales con IVA.
- Atajos: `F2` buscar · `F4` cobrar · `F8` vaciar · `+`/`−` cantidad · `Supr` quitar · `↑↓` navegar.
- Cobro con efectivo + tarjeta + transferencia, montos rápidos, cambio en vivo, tipo de documento y cliente.
- Ticket imprimible 80 mm (`window.print()` con estilos de impresión).
- Carrito persistido en `sessionStorage` por sucursal.
- `/ventas`: ventas del día, reimpresión y anulación (supervisores).
