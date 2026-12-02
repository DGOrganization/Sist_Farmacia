import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { RegistrarVentaRequest, Venta, VentaResumen } from '../models/venta.models';

@Injectable({ providedIn: 'root' })
export class VentaService {
  private readonly http = inject(HttpClient);
  private readonly api = `${environment.apiUrl}/ventas`;

  registrar(req: RegistrarVentaRequest): Observable<Venta> {
    return this.http.post<Venta>(this.api, req);
  }

  obtener(id: number): Observable<Venta> {
    return this.http.get<Venta>(`${this.api}/${id}`);
  }

  listar(filtro: { fecha?: string; turnoId?: number }): Observable<VentaResumen[]> {
    let params = new HttpParams();
    if (filtro.fecha) params = params.set('fecha', filtro.fecha);
    if (filtro.turnoId) params = params.set('turnoId', filtro.turnoId);
    return this.http.get<VentaResumen[]>(this.api, { params });
  }

  anular(id: number, motivo: string): Observable<Venta> {
    return this.http.post<Venta>(`${this.api}/${id}/anular`, { motivo });
  }
}
