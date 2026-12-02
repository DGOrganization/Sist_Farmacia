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
