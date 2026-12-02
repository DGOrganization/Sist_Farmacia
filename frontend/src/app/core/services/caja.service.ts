import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, map } from 'rxjs';
import { environment } from '../../../environments/environment';
import { CajaEstado, ResumenTurno, Turno } from '../models/caja.models';

@Injectable({ providedIn: 'root' })
export class CajaService {
  private readonly http = inject(HttpClient);
  private readonly api = `${environment.apiUrl}/cajas`;

  cajas(): Observable<CajaEstado[]> {
    return this.http.get<CajaEstado[]>(this.api);
  }

  /** Turno abierto del usuario en la sucursal activa, o null (204). */
  turnoActual(): Observable<Turno | null> {
    return this.http
      .get<Turno>(`${this.api}/turno-actual`, { observe: 'response' })
      .pipe(map((r) => (r.status === 204 ? null : r.body)));
  }

  abrirTurno(cajaId: number, montoApertura: number): Observable<Turno> {
    return this.http.post<Turno>(`${this.api}/turnos`, { cajaId, montoApertura });
  }

  resumen(turnoId: number): Observable<ResumenTurno> {
    return this.http.get<ResumenTurno>(`${this.api}/turnos/${turnoId}/resumen`);
  }

  movimiento(turnoId: number, tipo: 'INGRESO' | 'EGRESO', monto: number, motivo: string): Observable<ResumenTurno> {
    return this.http.post<ResumenTurno>(`${this.api}/turnos/${turnoId}/movimientos`, { tipo, monto, motivo });
  }

  cerrar(turnoId: number, efectivoDeclarado: number, observaciones: string | null): Observable<ResumenTurno> {
    return this.http.post<ResumenTurno>(`${this.api}/turnos/${turnoId}/cerrar`, { efectivoDeclarado, observaciones });
  }

  historial(desde?: string, hasta?: string): Observable<Turno[]> {
    let params = new HttpParams();
    if (desde) params = params.set('desde', desde);
    if (hasta) params = params.set('hasta', hasta);
    return this.http.get<Turno[]>(`${this.api}/turnos`, { params });
  }
}
