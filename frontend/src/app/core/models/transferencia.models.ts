export type EstadoTransferencia = 'SOLICITADA' | 'ENVIADA' | 'RECIBIDA' | 'CANCELADA';
export type Direccion = '' | 'ENTRANTES' | 'SALIENTES';

export interface LoteTransferido {
  numeroLote: string;
  fechaVencimiento: string;
  cantidad: number;
}

export interface LineaTransferencia {
  productoId: number;
  sku: string;
  nombreComercial: string;
  presentacion?: string;
  cantidadSolicitada: number;
  cantidadEnviada?: number;
  stockOrigen: number;
  lotes: LoteTransferido[];
}

export interface Transferencia {
  id: number;
  numero: string;
  estado: EstadoTransferencia;
  sucursalOrigenId: number;
  origen: string;
  sucursalDestinoId: number;
  destino: string;
  observaciones?: string;
  solicitadoPor: string;
  solicitadoEn: string;
  enviadoPor?: string;
  enviadoEn?: string;
  recibidoPor?: string;
  recibidoEn?: string;
  canceladoPor?: string;
  canceladoEn?: string;
  lineas: LineaTransferencia[];
}

export interface TransferenciaResumen {
  id: number;
  numero: string;
  estado: EstadoTransferencia;
  sucursalOrigenId: number;
  origen: string;
  sucursalDestinoId: number;
  destino: string;
  productos: number;
  unidades: number;
  solicitadoPor: string;
  solicitadoEn: string;
  actualizadoEn: string;
}

export const CLASE_ESTADO_TRANSF: Record<EstadoTransferencia, string> = {
  SOLICITADA: 'badge-info',
  ENVIADA: 'badge-warning',
  RECIBIDA: 'badge-success',
  CANCELADA: 'badge',
};

export const ETIQUETA_ESTADO_TRANSF: Record<EstadoTransferencia, string> = {
  SOLICITADA: 'Solicitada',
  ENVIADA: 'En tránsito',
  RECIBIDA: 'Recibida',
  CANCELADA: 'Cancelada',
};
