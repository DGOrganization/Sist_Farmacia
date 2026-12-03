# Fase 5 — Reportes y control de ventas

## Backend (`/api/reportes/*`, solo ADMIN y ENCARGADO)
Filtro común por query string: `desde`, `hasta` (por defecto últimos 30 días, zona `America/El_Salvador`,
máx. 1 año) y sucursal:
- `alcance=CADENA` → **todas** las sucursales (solo ADMIN);
- `sucursalId=<id>` → una sucursal **específica**, validada contra los permisos del usuario
  (el encargado solo ve las suyas; el administrador, cualquiera);
- sin ninguno → la sucursal activa.

| Ruta | Respuesta | Contenido |
|---|---|---|
| `resumen` | objeto | Ventas brutas y **netas de devoluciones**, tickets, ticket promedio, unidades, IVA, descuentos, devoluciones, venta neta, costo, **margen bruto** y %, anulaciones; incluye el **período anterior** equivalente. |
| `ventas-diarias` | tabla + totales | Serie diaria completa: ventas, bruto, devuelto, neto. |
| `franjas-horarias` | tabla + totales | Ventas, total y ticket promedio por hora (0–23). |
| `metodos-pago` | tabla + totales | Efectivo / tarjeta / transferencia. |
| `categorias` | tabla + totales | Productos, unidades, total, margen y % de participación por categoría. |
| `por-sucursal` | tabla + totales | Comparativo de la cadena (solo ADMIN): ventas, bruto, devuelto, ticket, margen. |
| `inventario-valorizado` | tabla + totales | Unidades y valor a costo/precio, por vencer (≤ 90 d) y vencido. |
| `top-productos?orden=TOTAL\|UNIDADES\|MARGEN` | **paginada** | Ranking de productos con categoría. |
| `por-cajero` | **paginada** | Ventas, anulaciones y total por cajero. |
| `cortes?soloDiferencias=` | **paginada** | Cortes cerrados; totales de esperado, contado, diferencia, faltantes y sobrantes. |
| `ventas` | **paginada** | Listado de ventas (incluidas anuladas) con devuelto; totales de bruto, devuelto y neto. |
| `ventas.csv` | archivo | Detalle por línea con cantidad y monto devuelto (`;` + BOM; protegido contra inyección de fórmulas). |

- Paginadas: `pagina`, `tamano` (máx. 200); responden `contenido`, `pagina`, `tamano`, `total` y `totales`
  calculados sobre **todo el filtro**, no solo la página.
- **Totales exactos**: se calculan en SQL / `BigDecimal` en el servidor; el frontend no suma montos.
- Devoluciones: se imputan por la **fecha de la devolución**. Venta neta = (total − IVA) − (devuelto − IVA devuelto);
  costo neto = costo vendido − costo de lo reintegrado al inventario (la merma sigue siendo costo).
- Margen bruto = venta neta − costo neto.

`db/seed/V1_2__ventas_historicas_demo.sql` (solo dev/test) genera ~45 días de ventas, pagos y turnos
cerrados con arqueo para poblar los reportes. Como solo cubre 45 días, la comparación del período
anterior (que retrocede otros 30) queda parcial y muestra variaciones infladas con los datos demo.

## Frontend `/reportes`
- Filtros en una fila: Hoy / 7 días / 30 días / este mes / rango, y **sucursal** (Todas — solo ADMIN — o cualquiera
  permitida; por defecto la activa).
- KPI con variación vs. período anterior (verde = mejora, rojo = empeora; en devoluciones y anulaciones, subir es malo).
- **Ventas netas por día** y **ventas por franja horaria** (con hora pico): columnas SVG propias (≤ 24 px,
  extremo redondeado de 4 px, cuadrícula de 1 px, etiqueta solo del máximo, tooltip por hover/foco y
  alternancia a **vista de tabla con totales**).
- Métodos de pago y **categorías** en barras horizontales; comparativo por sucursal (Todas) con tabla y total de cadena.
- Tablas paginadas con **fila de totales**: top productos, listado de ventas, ventas por cajero, cortes de caja
  (filtro «solo con diferencia»); inventario valorizado con total.
- **Imprimir**: oculta menú y controles y fuerza tema claro durante la impresión; los comprobantes (ticket,
  cortes) siguen imprimiéndose solos. **Exportar CSV** autenticado.
- Color de gráficos `--chart-1` (#0a9086 claro / #2bb0a3 oscuro): una sola serie, validada con el
  validador de paletas (banda de luminosidad, croma ≥ 0.1, contraste ≥ 3:1 sobre la superficie).
