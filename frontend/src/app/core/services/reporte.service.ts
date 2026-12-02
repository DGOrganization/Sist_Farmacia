import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import {
  Alcance, CajeroTotal, CorteCaja, FiltroReporte, InventarioValorizado, MetodoPagoTotal, ProductoTop,
  ResumenComparado, SucursalTotal, VentaDiaria,
} from '../models/reporte.models';

@Injectable({ providedIn: 'root' })
export class ReporteService {
  private readonly http = inject(HttpClient);
  private readonly api = `${environment.apiUrl}/reportes`;

  private params(f: FiltroReporte): HttpParams {
    return new HttpParams().set('desde', f.desde).set('hasta', f.hasta).set('alcance', f.alcance);
  }

  resumen(f: FiltroReporte): Observable<ResumenComparado> {
    return this.http.get<ResumenComparado>(`${this.api}/resumen`, { params: this.params(f) });
  }
  ventasDiarias(f: FiltroReporte): Observable<VentaDiaria[]> {
    return this.http.get<VentaDiaria[]>(`${this.api}/ventas-diarias`, { params: this.params(f) });
  }
  metodosPago(f: FiltroReporte): Observable<MetodoPagoTotal[]> {
    return this.http.get<MetodoPagoTotal[]>(`${this.api}/metodos-pago`, { params: this.params(f) });
  }
  topProductos(f: FiltroReporte, orden: string): Observable<ProductoTop[]> {
    return this.http.get<ProductoTop[]>(`${this.api}/top-productos`, { params: this.params(f).set('orden', orden).set('limite', 10) });
  }
  porSucursal(f: FiltroReporte): Observable<SucursalTotal[]> {
    return this.http.get<SucursalTotal[]>(`${this.api}/por-sucursal`, { params: this.params(f) });
  }
  porCajero(f: FiltroReporte): Observable<CajeroTotal[]> {
    return this.http.get<CajeroTotal[]>(`${this.api}/por-cajero`, { params: this.params(f) });
  }
  inventario(alcance: Alcance): Observable<InventarioValorizado[]> {
    return this.http.get<InventarioValorizado[]>(`${this.api}/inventario-valorizado`, { params: { alcance } });
  }
  cortes(f: FiltroReporte): Observable<CorteCaja[]> {
    return this.http.get<CorteCaja[]>(`${this.api}/cortes`, { params: this.params(f) });
  }
  /** Descarga autenticada del CSV (el token viaja por el interceptor). */
  csv(f: FiltroReporte): Observable<Blob> {
    return this.http.get(`${this.api}/ventas.csv`, { params: this.params(f), responseType: 'blob' });
  }
}
