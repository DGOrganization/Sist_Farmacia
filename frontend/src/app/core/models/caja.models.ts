export interface CajaEstado {
  id: number;
  nombre: string;
  turnoId?: number;
  cajero?: string;
}

export interface Turno {
  id: number;
  cajaId: number;
  caja: string;
  sucursalId: number;
  usuarioId: number;
  cajero: string;
  estado: 'ABIERTO' | 'CERRADO';
  montoApertura: number;
  abiertoEn: string;
  cerradoEn?: string;
  efectivoEsperado?: number;
  efectivoDeclarado?: number;
  diferencia?: number;
  observaciones?: string;
}

export interface Movimiento {
  id: number;
  tipo: 'INGRESO' | 'EGRESO';
  monto: number;
  motivo: string;
  usuario: string;
  creadoEn: string;
}

export interface ResumenTurno {
  turno: Turno;
  ventas: number;
  ventasAnuladas: number;
  totalVendido: number;
  totalAnulado: number;
  ventasEfectivo: number;
  ventasTarjeta: number;
  ventasTransferencia: number;
  ingresos: number;
  egresos: number;
  efectivoEsperado: number;
  movimientos: Movimiento[];
}

/** Denominaciones USD para el arqueo. */
export const DENOMINACIONES: { valor: number; etiqueta: string; tipo: 'billete' | 'moneda' }[] = [
  { valor: 100, etiqueta: '$100', tipo: 'billete' },
  { valor: 50, etiqueta: '$50', tipo: 'billete' },
  { valor: 20, etiqueta: '$20', tipo: 'billete' },
  { valor: 10, etiqueta: '$10', tipo: 'billete' },
  { valor: 5, etiqueta: '$5', tipo: 'billete' },
  { valor: 1, etiqueta: '$1', tipo: 'billete' },
  { valor: 1, etiqueta: '$1 moneda', tipo: 'moneda' },
  { valor: 0.25, etiqueta: '25¢', tipo: 'moneda' },
  { valor: 0.1, etiqueta: '10¢', tipo: 'moneda' },
  { valor: 0.05, etiqueta: '5¢', tipo: 'moneda' },
  { valor: 0.01, etiqueta: '1¢', tipo: 'moneda' },
];
