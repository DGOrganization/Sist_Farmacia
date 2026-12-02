# Fase 5 — Reportes y control de ventas

## Backend (`/api/reportes/*`, solo ADMIN y ENCARGADO)
Parámetros comunes: `desde`, `hasta` (por defecto últimos 30 días, zona `America/El_Salvador`, máx. 1 año)
y `alcance=SUCURSAL|CADENA` (CADENA solo ADMIN).

| Ruta | Contenido |
|---|---|
| `resumen` | Ventas, tickets, unidades, IVA, descuentos, venta neta, costo, **margen bruto** y %, ticket promedio, anulaciones; incluye el **período anterior** equivalente para variaciones. |
| `ventas-diarias` | Serie diaria completa (días sin ventas = 0). |
| `metodos-pago` | Total y transacciones por efectivo/tarjeta/transferencia. |
| `top-productos?orden=TOTAL\|UNIDADES\|MARGEN` | Top 10 productos. |
| `por-sucursal` | Comparativo de la cadena (solo ADMIN). |
| `por-cajero` | Ventas y anulaciones por cajero. |
| `inventario-valorizado` | Unidades y valor a costo/precio, por vencer (≤ 90 d) y vencido. |
| `cortes` | Cortes de caja cerrados con diferencias. |
| `ventas.csv` | Detalle exportable (`;` + BOM para Excel; campos protegidos contra inyección de fórmulas). |

Margen bruto = (total − IVA) − Σ(cantidad × costo del lote vendido).

`db/seed/V1_2__ventas_historicas_demo.sql` (solo dev/test) genera ~45 días de ventas, pagos y turnos
cerrados con arqueo para poblar los reportes. Como solo cubre 45 días, la comparación del período
anterior (que retrocede otros 30) queda parcial y muestra variaciones infladas con los datos demo.

## Frontend `/reportes`
- Filtros en una fila: 7 días / 30 días / este mes / rango, y alcance (ADMIN).
- KPI con variación vs. período anterior (verde = mejora, rojo = empeora; en anulaciones, subir es malo).
- **Ventas por día**: columnas SVG propias (≤ 24 px, extremo redondeado de 4 px, cuadrícula de 1 px,
  etiqueta solo del máximo, tooltip por hover/foco, alternancia a **vista de tabla**).
- Métodos de pago y comparativo por sucursal en barras horizontales; top productos con mini‑barra;
  inventario valorizado; cortes con faltante/sobrante; exportación CSV autenticada.
- Color de gráficos `--chart-1` (#0a9086 claro / #2bb0a3 oscuro): una sola serie, validada con el
  validador de paletas (banda de luminosidad, croma ≥ 0.1, contraste ≥ 3:1 sobre la superficie).
