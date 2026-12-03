import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { Pagina } from '../models/api.models';
import {
  ExistenciaSucursal,
  FiltroBusqueda,
  IngresoLoteRequest,
  Opcion,
  ProductoDetalle,
  ProductoRequest,
  ProductoResumen,
  ResumenAlertas,
} from '../models/catalogo.models';

@Injectable({ providedIn: 'root' })
export class CatalogoService {
  private readonly http = inject(HttpClient);
  private readonly api = environment.apiUrl;

  buscar(f: FiltroBusqueda): Observable<Pagina<ProductoResumen>> {
    let params = new HttpParams().set('pagina', f.pagina ?? 0).set('tamano', f.tamano ?? 25);
    if (f.q?.trim()) params = params.set('q', f.q.trim());
    if (f.categoriaId) params = params.set('categoriaId', f.categoriaId);
    if (f.alerta) params = params.set('alerta', f.alerta);
    return this.http.get<Pagina<ProductoResumen>>(`${this.api}/productos`, { params });
  }

  porCodigo(codigo: string): Observable<ProductoResumen> {
    return this.http.get<ProductoResumen>(`${this.api}/productos/codigo/${encodeURIComponent(codigo)}`);
  }

  detalle(id: number): Observable<ProductoDetalle> {
    return this.http.get<ProductoDetalle>(`${this.api}/productos/${id}`);
  }

  existencias(id: number): Observable<ExistenciaSucursal[]> {
    return this.http.get<ExistenciaSucursal[]>(`${this.api}/productos/${id}/existencias`);
  }

  alertas(): Observable<ResumenAlertas> {
    return this.http.get<ResumenAlertas>(`${this.api}/inventario/alertas`);
  }

  categorias(): Observable<Opcion[]> {
    return this.http.get<Opcion[]>(`${this.api}/categorias`);
  }

  laboratorios(): Observable<Opcion[]> {
    return this.http.get<Opcion[]>(`${this.api}/laboratorios`);
  }

  crear(p: ProductoRequest): Observable<{ id: number }> {
    return this.http.post<{ id: number }>(`${this.api}/productos`, p);
  }

  actualizar(id: number, p: ProductoRequest): Observable<void> {
    return this.http.put<void>(`${this.api}/productos/${id}`, p);
  }

  ingresarLote(r: IngresoLoteRequest): Observable<{ loteId: number }> {
    return this.http.post<{ loteId: number }>(`${this.api}/inventario/lotes`, r);
  }
}
