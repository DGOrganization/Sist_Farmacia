# Fase 4 — Cajas (cierre/corte) y transferencias entre sucursales

## Caja
| Método | Ruta | Rol | Descripción |
|---|---|---|---|
| GET | `/api/cajas/turnos?desde=&hasta=` | todos | Historial de turnos (cajero: propios). |
| GET | `/api/cajas/turnos/{id}/resumen` | titular / supervisor | **Corte X** (abierto) o **Z** (cerrado): ventas por método, anuladas, ingresos/egresos, efectivo esperado. |
| POST | `/api/cajas/turnos/{id}/movimientos` | titular / supervisor | Ingreso o egreso de efectivo con motivo (el egreso no puede superar el efectivo disponible). |
| POST | `/api/cajas/turnos/{id}/cerrar` | titular / supervisor | Cierre con arqueo: `diferencia = declarado − esperado`; si ≠ 0, observación obligatoria. |

`efectivo esperado = fondo + efectivo aplicado en ventas completadas + ingresos − egresos`.
El cierre toma `FOR UPDATE` sobre el turno: espera a las ventas en curso (`FOR SHARE`) y a partir de ahí
ninguna venta nueva puede usarlo. Las ventas de un turno cerrado no se pueden anular.

## Transferencias
Estados: `SOLICITADA → ENVIADA (en tránsito) → RECIBIDA`, o `CANCELADA` antes del envío.

| Método | Ruta | Regla |
|---|---|---|
| POST | `/api/transferencias` | ADMIN/ENCARGADO; la sucursal activa debe ser origen **o** destino (permite solicitar o enviar). |
| POST | `/api/transferencias/{id}/enviar` | Solo desde el **origen**. Cantidades ajustables ≤ solicitado. Descuenta por FEFO y registra los lotes que viajan. Todo o nada. |
| POST | `/api/transferencias/{id}/recibir` | Solo en el **destino**. Ingresa los mismos lotes (número y vencimiento). |
| POST | `/api/transferencias/{id}/cancelar` | Origen o destino, solo si está SOLICITADA. |
| GET | `/api/transferencias?direccion=ENTRANTES\|SALIENTES&estado=` | Listado de la sucursal activa. |
| GET | `/api/sucursales/directorio` | Sucursales activas para elegir origen/destino. |

## Frontend
- `/caja`: estado del turno, KPI de efectivo/tarjeta/transferencia, movimientos, **corte X** imprimible,
  **cierre** con conteo por denominaciones (billetes y monedas USD), diferencia en verde/ámbar/rojo,
  **corte Z** imprimible e historial de turnos del día.
- `/transferencias`: pestañas entrantes/salientes/todas, filtro por estado, alta (solicitar o enviar) con
  disponibilidad en origen, panel con línea de tiempo, lotes enviados y acciones según estado y sucursal.
