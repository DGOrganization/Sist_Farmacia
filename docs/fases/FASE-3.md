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
| POST | `/api/ventas/{id}/anular` | ADMIN, ENCARGADO | Anulación con motivo; devuelve stock a los lotes de origen. Solo con el turno abierto y si la venta no tiene devoluciones. |
| POST | `/api/ventas/{id}/devoluciones` | ADMIN, ENCARGADO | **Devolución parcial o total** (ver abajo). |
| GET | `/api/ventas/parametros` | todos | Descuento máximo por línea y plazo de devolución. |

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

### Devoluciones (`DevolucionService`, migración `V2__devoluciones.sql`)
- Una venta admite varias devoluciones mientras queden unidades; nunca se devuelve más de lo vendido por línea.
- Plazo configurable `app.ventas.dias-devolucion` (30 días por defecto); no aplica a ventas anuladas.
- Cada producto devuelto se marca **apto** (vuelve a su lote de origen y al inventario) o **no apto** (merma, no reingresa).
- El monto se prorratea sobre lo realmente cobrado en cada fila (precio histórico, descuento e IVA incluidos);
  al devolver lo último de una fila se usa el residuo exacto, así una devolución total reintegra exactamente lo cobrado.
- Reembolso en efectivo: exige turno abierto de quien devuelve, valida el efectivo disponible y genera un
  **egreso de caja vinculado** (`movimientos_caja.devolucion_id`), de modo que el corte de caja cuadra solo.
- Correlativo propio por sucursal (`CEN-D-00000001`) y auditoría `DEVOLUCION_REGISTRADA`.

### Precios históricos
`detalle_venta` guarda precio unitario, descuento, IVA, total y costo del lote al momento de la venta:
los reportes y devoluciones no dependen del precio actual del producto.

Pruebas de integración (`VentaIntegracionTest`, PostgreSQL real): FEFO con lote vencido, idempotencia,
rollback total por stock insuficiente, receta, pago insuficiente, anulación y **dos ventas concurrentes
sobre las últimas 3 unidades** (una 201, otra 409, stock final 1).
`DevolucionIntegracionTest`: devoluciones parciales que suman exactamente lo cobrado con descuento, merma,
exceso de cantidad, permisos, bloqueo de anulación y tope de descuento.

## Frontend
- `/pos`: apertura de turno si no hay; búsqueda/escaneo (Enter con código exacto → lector), resultados con
  stock y aviso de disponibilidad en otras sucursales, carrito con stepper, captura de receta, totales con IVA.
- Atajos: `F2` buscar · `F4` cobrar · `F8` vaciar · `+`/`−` cantidad · `Supr` quitar · `↑↓` navegar.
- Cobro con efectivo + tarjeta + transferencia, montos rápidos, cambio en vivo, tipo de documento y cliente.
- Ticket imprimible 80 mm (`window.print()` con estilos de impresión).
- Carrito persistido en `sessionStorage` por sucursal.
- **Descuento por línea** en el carrito (botón «Desc.», tope informado por el servidor), con el ahorro visible por línea y en totales.
- `/ventas`: ventas del día con estado (completada, devolución parcial, devuelta, anulada), totales bruto/devuelto/neto,
  reimpresión, anulación y **devolución** (supervisores) con cantidades por producto, apto/merma, medio de reembolso
  y reembolso estimado; el ticket muestra las devoluciones y el neto.
