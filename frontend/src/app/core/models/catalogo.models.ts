export type Alerta = 'AGOTADO' | 'STOCK_BAJO' | 'POR_VENCER' | 'VENCIDO';

export interface ProductoResumen {
  id: number;
  sku: string;
  codigoBarras?: string;
  nombreComercial: string;
  principioActivo?: string;
  concentracion?: string;
  formaFarmaceutica?: string;
  presentacion?: string;
  categoria?: string;
  laboratorio?: string;
  precioVenta: number;
  impuestoPct: number;
  requiereReceta: boolean;
  controlado: boolean;
  stockLocal: number;
  stockMinimo: number;
  stockOtrasSucursales: number;
  proximoVencimiento?: string;
  alertas: Alerta[];
}

export interface LoteInfo {
  id: number;
  numeroLote: string;
  fechaVencimiento: string;
  cantidad: number;
  costoUnitario?: number;
  diasParaVencer: number;
}

export interface ExistenciaSucursal {
  sucursalId: number;
  codigo: string;
  nombre: string;
  existencia: number;
  esActiva: boolean;
}

export interface ProductoDetalle {
  producto: ProductoResumen;
  categoriaId?: number;
  laboratorioId?: number;
  costoReferencia?: number;
  ubicacion?: string;
  lotes: LoteInfo[];
  existencias: ExistenciaSucursal[];
}

export interface Opcion {
  id: number;
  nombre: string;
}

export interface ResumenAlertas {
  agotados: number;
  stockBajo: number;
  porVencer: number;
  vencidos: number;
  diasUmbral: number;
}

export interface ProductoRequest {
  sku: string;
  codigoBarras?: string | null;
  nombreComercial: string;
  principioActivo?: string | null;
  concentracion?: string | null;
  formaFarmaceutica?: string | null;
  presentacion?: string | null;
  categoriaId?: number | null;
  laboratorioId?: number | null;
  precioVenta: number;
  costoReferencia: number;
  impuestoPct: number;
  requiereReceta: boolean;
  controlado: boolean;
  stockMinimo: number;
}

export interface IngresoLoteRequest {
  productoId: number;
  numeroLote: string;
  fechaVencimiento: string;
  cantidad: number;
  costoUnitario: number;
}

export interface FiltroBusqueda {
  q?: string;
  categoriaId?: number | null;
  alerta?: Alerta | null;
  pagina?: number;
  tamano?: number;
}

export const ETIQUETA_ALERTA: Record<Alerta, string> = {
  AGOTADO: 'Agotado',
  STOCK_BAJO: 'Stock bajo',
  POR_VENCER: 'Por vencer',
  VENCIDO: 'Lote vencido',
};

export const CLASE_ALERTA: Record<Alerta, string> = {
  AGOTADO: 'badge-danger',
  STOCK_BAJO: 'badge-warning',
  POR_VENCER: 'badge-warning',
  VENCIDO: 'badge-danger',
};
