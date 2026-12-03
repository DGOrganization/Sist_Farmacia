/**
 * Cálculo de montos en centavos enteros, idéntico al del backend (HALF_UP por línea):
 *   bruto = precio × cantidad; descuento = round(bruto × pct / 100); total = bruto − descuento;
 *   impuesto (incluido) = round(total − total / (1 + iva/100)).
 */
export function aCentavos(v: number): number {
  return Math.round(v * 100);
}

export function calcularLinea(precio: number, cantidad: number, descuentoPct: number, ivaPct: number) {
  const bruto = aCentavos(precio) * cantidad;
  const descuento = Math.round((bruto * Math.round(descuentoPct * 100)) / 10000);
  const total = bruto - descuento;
  const impuesto = ivaPct > 0 ? Math.round(total - total / (1 + ivaPct / 100)) : 0;
  return { bruto, descuento, total, impuesto };
}

export function desdeCentavos(c: number): number {
  return c / 100;
}
