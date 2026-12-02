import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import {
  CajeroTotal, CategoriaTotal, CorteCaja, FiltroReporte, FranjaHoraria, InventarioValorizado, MetodoPagoTotal,
  PaginaReporte, ProductoTop, ResumenComparado, SucursalTotal, TablaReporte, VentaDiaria, VentaListado,
} from '../models/reporte.models';

@Injectable({ providedIn: 'root' })
export class ReporteService {
  private readonly http = inject(HttpClient);
  private readonly api = `${environment.apiUrl}/reportes`;

  private params(f: FiltroReporte, extra: Record<string, string | number | boolean> = {}): HttpParams {
    let p = new HttpParams().set('desde', f.desde).set('hasta', f.hasta);
    p = f.sucursalId === 'TODAS' ? p.set('alcance', 'CADENA') : p.set('sucursalId', f.sucursalId);
    Object.entries(extra).forEach(([k, v]) => (p = p.set(k, v)));
    return p;
  }

  resumen(f: FiltroReporte) {
    return this.http.get<ResumenComparado>(`${this.api}/resumen`, { params: this.params(f) });
  }
  ventasDiarias(f: FiltroReporte) {
    return this.http.get<TablaReporte<VentaDiaria>>(`${this.api}/ventas-diarias`, { params: this.params(f) });
  }
  franjasHorarias(f: FiltroReporte) {
    return this.http.get<TablaReporte<FranjaHoraria>>(`${this.api}/franjas-horarias`, { params: this.params(f) });
  }
  metodosPago(f: FiltroReporte) {
    return this.http.get<TablaReporte<MetodoPagoTotal>>(`${this.api}/metodos-pago`, { params: this.params(f) });
  }
  categorias(f: FiltroReporte) {
    return this.http.get<TablaReporte<CategoriaTotal>>(`${this.api}/categorias`, { params: this.params(f) });
  }
  porSucursal(f: FiltroReporte) {
    return this.http.get<TablaReporte<SucursalTotal>>(`${this.api}/por-sucursal`, { params: this.params(f) });
  }
  inventario(f: FiltroReporte) {
    return this.http.get<TablaReporte<InventarioValorizado>>(`${this.api}/inventario-valorizado`, { params: this.params(f) });
  }
  topProductos(f: FiltroReporte, orden: string, pagina: number, tamano = 10) {
    return this.http.get<PaginaReporte<ProductoTop>>(`${this.api}/top-productos`, { params: this.params(f, { orden, pagina, tamano }) });
  }
  porCajero(f: FiltroReporte, pagina: number, tamano = 10) {
    return this.http.get<PaginaReporte<CajeroTotal>>(`${this.api}/por-cajero`, { params: this.params(f, { pagina, tamano }) });
  }
  cortes(f: FiltroReporte, soloDiferencias: boolean, pagina: number, tamano = 10) {
    return this.http.get<PaginaReporte<CorteCaja>>(`${this.api}/cortes`, { params: this.params(f, { soloDiferencias, pagina, tamano }) });
  }
  ventas(f: FiltroReporte, pagina: number, tamano = 15) {
    return this.http.get<PaginaReporte<VentaListado>>(`${this.api}/ventas`, { params: this.params(f, { pagina, tamano }) });
  }
  /** Descarga autenticada del CSV (el token viaja por el interceptor). */
  csv(f: FiltroReporte): Observable<Blob> {
    return this.http.get(`${this.api}/ventas.csv`, { params: this.params(f), responseType: 'blob' });
  }
}
