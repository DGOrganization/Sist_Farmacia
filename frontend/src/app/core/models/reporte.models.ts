/** Filtro de reportes. sucursalId = 'TODAS' (solo ADMIN) o el id de una sucursal permitida. */
export interface FiltroReporte {
  desde: string;
  hasta: string;
  sucursalId: number | 'TODAS';
}

/** Tabla completa con fila de totales calculada en el servidor. */
export interface TablaReporte<T> {
  filas: T[];
  totales: Record<string, number>;
}

/** Página de una tabla larga; totales del filtro completo. */
export interface PaginaReporte<T> {
  contenido: T[];
  pagina: number;
  tamano: number;
  total: number;
  totales: Record<string, number>;
}

export interface Resumen {
  ventas: number;
  anuladas: number;
  totalAnulado: number;
  unidades: number;
  total: number;
  impuesto: number;
  descuento: number;
  devoluciones: number;
  totalDevuelto: number;
  totalNeto: number;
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
  alcance: string;
}

export interface VentaDiaria { fecha: string; ventas: number; total: number; devuelto: number; neto: number; }
export interface FranjaHoraria { hora: number; ventas: number; total: number; ticketPromedio: number; }
export interface MetodoPagoTotal { metodo: string; transacciones: number; total: number; }
export interface CategoriaTotal { categoria: string; productos: number; unidades: number; total: number; margen: number; participacionPct: number; }
export interface ProductoTop { productoId: number; sku: string; nombreComercial: string; presentacion?: string; categoria: string; unidades: number; total: number; margen: number; }
export interface SucursalTotal { sucursalId: number; codigo: string; nombre: string; ventas: number; total: number; devuelto: number; ticketPromedio: number; margenBruto: number; }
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
export interface VentaListado {
  id: number; creadoEn: string; sucursal: string; numero: string; tipoDocumento: string; estado: string;
  cajero: string; metodos?: string; articulos: number; total: number; devuelto: number;
}
