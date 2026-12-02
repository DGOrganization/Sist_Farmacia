export type Rol = 'ADMIN' | 'ENCARGADO' | 'CAJERO';

export interface Sucursal {
  id: number;
  codigo: string;
  nombre: string;
  direccion?: string;
  telefono?: string;
}

export interface PerfilUsuario {
  id: number;
  username: string;
  nombreCompleto: string;
  rol: Rol;
  sucursales: Sucursal[];
}

export interface LoginRequest {
  username: string;
  password: string;
}

export interface LoginResponse {
  token: string;
  expiraEn: string;
  usuario: PerfilUsuario;
}

export const ETIQUETA_ROL: Record<Rol, string> = {
  ADMIN: 'Administrador',
  ENCARGADO: 'Encargado de sucursal',
  CAJERO: 'Cajero',
};
