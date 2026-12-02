export type Alcance = 'SUCURSAL' | 'CADENA';

export interface FiltroReporte {
  desde: string;
  hasta: string;
  alcance: Alcance;
}

export interface Resumen {
  ventas: number;
  anuladas: number;
  totalAnulado: number;
  unidades: number;
  total: number;
  impuesto: number;
  descuento: number;
  ventaNeta: number;
  costo: number;
  margenBruto: number;
  margenPct: number;
  ticketPromedio: number;
}

export interface ResumenComparado {
  actual: Resumen;
  anterior: Resumen;
  anteriorDesde: string;
  anteriorHasta: string;
}

export interface VentaDiaria { fecha: string; ventas: number; total: number; }
export interface MetodoPagoTotal { metodo: string; transacciones: number; total: number; }
export interface ProductoTop { productoId: number; sku: string; nombreComercial: string; presentacion?: string; unidades: number; total: number; margen: number; }
export interface SucursalTotal { sucursalId: number; codigo: string; nombre: string; ventas: number; total: number; ticketPromedio: number; margenBruto: number; }
export interface CajeroTotal { cajero: string; sucursal: string; ventas: number; anuladas: number; total: number; }
export interface InventarioValorizado {
  sucursalId: number; codigo: string; nombre: string; productos: number; unidades: number;
  valorCosto: number; valorVenta: number; unidadesPorVencer: number; valorPorVencer: number;
  unidadesVencidas: number; valorVencido: number;
}
export interface CorteCaja {
  turnoId: number; sucursal: string; caja: string; cajero: string; abiertoEn: string; cerradoEn: string;
  efectivoEsperado: number; efectivoDeclarado: number; diferencia: number; observaciones?: string;
}
