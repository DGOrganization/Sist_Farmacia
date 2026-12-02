import { Routes } from '@angular/router';
import { autenticadoGuard, invitadoGuard, rolGuard } from './core/guards/auth.guard';
import { Shell } from './layout/shell';

export const routes: Routes = [
  {
    path: 'login',
    canActivate: [invitadoGuard],
    title: 'Iniciar sesión · Farmacia POS',
    loadComponent: () => import('./features/auth/login.page').then((m) => m.LoginPage),
  },
  {
    path: '',
    component: Shell,
    canActivate: [autenticadoGuard],
    children: [
      { path: '', pathMatch: 'full', redirectTo: 'inicio' },
      {
        path: 'inicio',
        title: 'Inicio · Farmacia POS',
        loadComponent: () => import('./features/inicio/inicio.page').then((m) => m.InicioPage),
      },
      {
        path: 'pos',
        title: 'Punto de venta · Farmacia POS',
        loadComponent: () => import('./features/pos/pos.page').then((m) => m.PosPage),
      },
      {
        path: 'ventas',
        title: 'Ventas · Farmacia POS',
        loadComponent: () => import('./features/ventas/ventas.page').then((m) => m.VentasPage),
      },
      {
        path: 'caja',
        title: 'Caja · Farmacia POS',
        loadComponent: () => import('./features/caja/caja.page').then((m) => m.CajaPage),
      },
      {
        path: 'transferencias',
        title: 'Transferencias · Farmacia POS',
        loadComponent: () => import('./features/transferencias/transferencias.page').then((m) => m.TransferenciasPage),
      },
      {
        path: 'reportes',
        title: 'Reportes · Farmacia POS',
        canActivate: [rolGuard('ADMIN', 'ENCARGADO')],
        loadComponent: () => import('./features/reportes/reportes.page').then((m) => m.ReportesPage),
      },
      {
        path: 'catalogo',
        title: 'Catálogo · Farmacia POS',
        loadComponent: () => import('./features/catalogo/catalogo.page').then((m) => m.CatalogoPage),
      },
    ],
  },
  { path: '**', redirectTo: '' },
];
