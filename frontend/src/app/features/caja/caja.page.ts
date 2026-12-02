import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { toObservable, toSignal } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { catchError, map, of, startWith, switchMap } from 'rxjs';
import { mensajeError } from '../../core/models/api.models';
import { ResumenTurno, Turno } from '../../core/models/caja.models';
import { AuthService } from '../../core/services/auth.service';
import { CajaService } from '../../core/services/caja.service';
import { SucursalContextService } from '../../core/services/sucursal-context.service';
import { MonedaPipe } from '../../shared/pipes/moneda.pipe';
import { EstadoVista } from '../../shared/ui/estado-vista';
import { Icon } from '../../shared/ui/icon';
import { AperturaTurno } from '../pos/apertura-turno';
import { CierreDialog } from './cierre.dialog';
import { CorteTicket } from './corte-ticket';

type Vista =
  | { estado: 'cargando' }
  | { estado: 'error'; mensaje: string }
  | { estado: 'listo'; resumen: ResumenTurno | null };

@Component({
  selector: 'app-caja-page',
  imports: [FormsModule, DatePipe, MonedaPipe, Icon, EstadoVista, AperturaTurno, CierreDialog, CorteTicket],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './caja.page.html',
  styleUrl: './caja.page.scss',
})
export class CajaPage {
  private readonly cajas = inject(CajaService);
  protected readonly auth = inject(AuthService);
  protected readonly ctx = inject(SucursalContextService);

  private readonly recarga = signal(0);
  protected readonly esSupervisor = computed(() => this.auth.tieneRol('ADMIN', 'ENCARGADO'));

  protected readonly vista = toSignal(
    toObservable(computed(() => ({ s: this.ctx.activa()?.id, r: this.recarga() }))).pipe(
      switchMap(() =>
        this.cajas.turnoActual().pipe(
          switchMap((t) => (t ? this.cajas.resumen(t.id) : of(null))),
          map((resumen): Vista => ({ estado: 'listo', resumen })),
          catchError((e) => of<Vista>({ estado: 'error', mensaje: mensajeError(e) })),
          startWith<Vista>({ estado: 'cargando' }),
        ),
      ),
    ),
    { initialValue: { estado: 'cargando' } as Vista },
  );
  protected readonly resumen = computed(() => {
    const v = this.vista();
    return v.estado === 'listo' ? v.resumen : null;
  });

  protected readonly historial = toSignal(
    toObservable(computed(() => ({ s: this.ctx.activa()?.id, r: this.recarga() }))).pipe(
      switchMap(() => this.cajas.historial().pipe(catchError(() => of([] as Turno[])))),
    ),
    { initialValue: [] as Turno[] },
  );

  // Movimientos
  protected tipoMov: 'INGRESO' | 'EGRESO' = 'EGRESO';
  protected montoMov: number | null = null;
  protected motivoMov = '';
  protected readonly guardandoMov = signal(false);
  protected readonly errorMov = signal<string | null>(null);

  // Diálogos
  protected readonly cierreDe = signal<ResumenTurno | null>(null);
  protected readonly corteVisible = signal<ResumenTurno | null>(null);

  registrarMovimiento(): void {
    const r = this.resumen();
    if (!r || !this.montoMov || this.montoMov <= 0 || !this.motivoMov.trim()) {
      this.errorMov.set('Indique monto y motivo.');
      return;
    }
    this.guardandoMov.set(true);
    this.errorMov.set(null);
    this.cajas.movimiento(r.turno.id, this.tipoMov, this.montoMov, this.motivoMov.trim()).subscribe({
      next: () => {
        this.guardandoMov.set(false);
        this.montoMov = null;
        this.motivoMov = '';
        this.recarga.update((n) => n + 1);
      },
      error: (e) => {
        this.guardandoMov.set(false);
        this.errorMov.set(mensajeError(e, 'No se pudo registrar el movimiento.'));
      },
    });
  }

  verCorte(turnoId: number): void {
    this.cajas.resumen(turnoId).subscribe({ next: (r) => this.corteVisible.set(r) });
  }

  cerrarTurnoDe(r: ResumenTurno): void {
    this.corteVisible.set(null);
    this.cierreDe.set(r);
  }

  alCerrar(r: ResumenTurno): void {
    this.cierreDe.set(null);
    this.corteVisible.set(r);
    this.recarga.update((n) => n + 1);
  }

  refrescar(): void {
    this.recarga.update((n) => n + 1);
  }

  imprimir(): void {
    window.print();
  }
}
