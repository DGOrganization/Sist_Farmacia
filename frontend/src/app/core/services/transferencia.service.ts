import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, shareReplay } from 'rxjs';
import { environment } from '../../../environments/environment';
import { Sucursal } from '../models/auth.models';
import { Direccion, Transferencia, TransferenciaResumen } from '../models/transferencia.models';

@Injectable({ providedIn: 'root' })
export class TransferenciaService {
  private readonly http = inject(HttpClient);
  private readonly api = `${environment.apiUrl}/transferencias`;

  /** Todas las sucursales activas (para elegir origen/destino). */
  readonly directorio$: Observable<Sucursal[]> = this.http
    .get<Sucursal[]>(`${environment.apiUrl}/sucursales/directorio`)
    .pipe(shareReplay({ bufferSize: 1, refCount: false }));

  listar(direccion: Direccion, estado?: string): Observable<TransferenciaResumen[]> {
    let params = new HttpParams();
    if (direccion) params = params.set('direccion', direccion);
    if (estado) params = params.set('estado', estado);
    return this.http.get<TransferenciaResumen[]>(this.api, { params });
  }

  obtener(id: number): Observable<Transferencia> {
    return this.http.get<Transferencia>(`${this.api}/${id}`);
  }

  crear(req: {
    sucursalOrigenId: number;
    sucursalDestinoId: number;
    items: { productoId: number; cantidad: number }[];
    observaciones?: string | null;
  }): Observable<Transferencia> {
    return this.http.post<Transferencia>(this.api, req);
  }

  enviar(id: number, items: { productoId: number; cantidad: number }[]): Observable<Transferencia> {
    return this.http.post<Transferencia>(`${this.api}/${id}/enviar`, { items });
  }

  recibir(id: number): Observable<Transferencia> {
    return this.http.post<Transferencia>(`${this.api}/${id}/recibir`, {});
  }

  cancelar(id: number): Observable<Transferencia> {
    return this.http.post<Transferencia>(`${this.api}/${id}/cancelar`, {});
  }
}
