import { Rol } from '../core/models/auth.models';

export interface ItemNav {
  ruta: string;
  etiqueta: string;
  icono: string;
  roles: Rol[];
  atajo?: string;
}

const TODOS: Rol[] = ['ADMIN', 'ENCARGADO', 'CAJERO'];

/** Menú lateral. Cada fase agrega sus módulos aquí. */
export const NAV_ITEMS: ItemNav[] = [
  { ruta: '/inicio', etiqueta: 'Inicio', icono: 'house', roles: TODOS },
  { ruta: '/pos', etiqueta: 'Punto de venta', icono: 'shopping-cart', roles: TODOS },
  { ruta: '/ventas', etiqueta: 'Ventas', icono: 'receipt', roles: TODOS },
  { ruta: '/caja', etiqueta: 'Caja y cortes', icono: 'wallet', roles: TODOS },
  { ruta: '/catalogo', etiqueta: 'Catálogo e inventario', icono: 'package-search', roles: TODOS },
  { ruta: '/transferencias', etiqueta: 'Transferencias', icono: 'arrow-left-right', roles: TODOS },
  { ruta: '/reportes', etiqueta: 'Reportes', icono: 'chart-column', roles: ['ADMIN', 'ENCARGADO'] },
];
