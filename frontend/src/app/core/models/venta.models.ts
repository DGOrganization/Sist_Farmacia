export type TipoDocumento = 'TICKET' | 'FACTURA' | 'CREDITO_FISCAL';
export type MetodoPago = 'EFECTIVO' | 'TARJETA' | 'TRANSFERENCIA';

export interface ItemVenta {
  productoId: number;
  cantidad: number;
  descuentoPct?: number;
  numeroReceta?: string | null;
}

export interface PagoVenta {
  metodo: MetodoPago;
  /** EFECTIVO: monto entregado por el cliente. Otros: monto cobrado. */
  monto: number;
  referencia?: string | null;
}

export interface RegistrarVentaRequest {
  claveIdempotencia: string;
  tipoDocumento: TipoDocumento;
  clienteNombre?: string | null;
  clienteDocumento?: string | null;
  items: ItemVenta[];
  pagos: PagoVenta[];
}

export interface LoteVendido {
  numeroLote: string;
  fechaVencimiento: string;
  cantidad: number;
}

export interface LineaVenta {
  productoId: number;
  sku: string;
  nombreComercial: string;
  presentacion?: string;
  cantidad: number;
  precioUnitario: number;
  descuento: number;
  impuesto: number;
  total: number;
  numeroReceta?: string;
  lotes: LoteVendido[];
  cantidadDevuelta: number;
}

export interface PagoRegistrado {
  metodo: MetodoPago;
  monto: number;
  montoRecibido?: number;
  cambio: number;
  referencia?: string;
}

export interface Venta {
  id: number;
  numero: string;
  tipoDocumento: TipoDocumento;
  estado: 'COMPLETADA' | 'ANULADA';
  sucursalId: number;
  sucursal: string;
  turnoId: number;
  caja: string;
  cajero: string;
  clienteNombre?: string;
  clienteDocumento?: string;
  subtotal: number;
  impuesto: number;
  descuento: number;
  total: number;
  cambio: number;
  creadoEn: string;
  motivoAnulacion?: string;
  anuladaEn?: string;
  lineas: LineaVenta[];
  pagos: PagoRegistrado[];
  totalDevuelto: number;
  devoluciones: DevolucionRegistrada[];
}

export interface LineaDevuelta {
  productoId: number;
  nombreComercial: string;
  cantidad: number;
  total: number;
  reintegrado: boolean;
}

export interface DevolucionRegistrada {
  id: number;
  numero: string;
  creadoEn: string;
  usuario: string;
  motivo: string;
  metodoReembolso: MetodoPago;
  referencia?: string;
  total: number;
  impuesto: number;
  lineas: LineaDevuelta[];
}

export interface DevolucionRequest {
  motivo: string;
  metodoReembolso: MetodoPago;
  referencia?: string | null;
  items: { productoId: number; cantidad: number; reintegrar: boolean }[];
}

export interface ParametrosVenta {
  descuentoMaxPct: number;
  diasDevolucion: number;
}

export interface VentaResumen {
  id: number;
  numero: string;
  tipoDocumento: TipoDocumento;
  estado: 'COMPLETADA' | 'ANULADA';
  cajero: string;
  clienteNombre?: string;
  total: number;
  articulos: number;
  metodos?: string;
  creadoEn: string;
  totalDevuelto: number;
}

export const ETIQUETA_METODO: Record<MetodoPago, string> = {
  EFECTIVO: 'Efectivo',
  TARJETA: 'Tarjeta',
  TRANSFERENCIA: 'Transferencia',
};

export const ETIQUETA_DOCUMENTO: Record<TipoDocumento, string> = {
  TICKET: 'Ticket',
  FACTURA: 'Factura consumidor final',
  CREDITO_FISCAL: 'Crédito fiscal',
};
