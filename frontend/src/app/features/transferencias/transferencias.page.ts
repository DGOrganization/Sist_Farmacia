import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { toObservable, toSignal } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { catchError, map, of, startWith, switchMap } from 'rxjs';
import { mensajeError } from '../../core/models/api.models';
import {
  CLASE_ESTADO_TRANSF,
  Direccion,
  ETIQUETA_ESTADO_TRANSF,
  Transferencia,
  TransferenciaResumen,
} from '../../core/models/transferencia.models';
import { AuthService } from '../../core/services/auth.service';
import { SucursalContextService } from '../../core/services/sucursal-context.service';
import { TransferenciaService } from '../../core/services/transferencia.service';
import { FechaCortaPipe } from '../../shared/pipes/fecha-corta.pipe';
import { EstadoVista } from '../../shared/ui/estado-vista';
import { Icon } from '../../shared/ui/icon';
import { NuevaTransferenciaDialog } from './nueva-transferencia.dialog';

type Vista = { estado: 'cargando' } | { estado: 'error'; mensaje: string } | { estado: 'listo'; items: TransferenciaResumen[] };

@Component({
  selector: 'app-transferencias-page',
  imports: [FormsModule, DatePipe, FechaCortaPipe, Icon, EstadoVista, NuevaTransferenciaDialog],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './transferencias.page.html',
  styleUrl: './transferencias.page.scss',
})
export class TransferenciasPage {
  private readonly api = inject(TransferenciaService);
  protected readonly auth = inject(AuthService);
  protected readonly ctx = inject(SucursalContextService);
  protected readonly claseEstado = CLASE_ESTADO_TRANSF;
  protected readonly etiquetaEstado = ETIQUETA_ESTADO_TRANSF;

  protected readonly direccion = signal<Direccion>('ENTRANTES');
  protected readonly estado = signal('');
  private readonly recarga = signal(0);
  protected readonly esSupervisor = computed(() => this.auth.tieneRol('ADMIN', 'ENCARGADO'));
  protected readonly nuevaAbierta = signal(false);

  protected readonly vista = toSignal(
    toObservable(computed(() => ({ d: this.direccion(), e: this.estado(), s: this.ctx.activa()?.id, r: this.recarga() }))).pipe(
      switchMap(({ d, e }) =>
        this.api.listar(d, e).pipe(
          map((items): Vista => ({ estado: 'listo', items })),
          catchError((err) => of<Vista>({ estado: 'error', mensaje: mensajeError(err) })),
          startWith<Vista>({ estado: 'cargando' }),
        ),
      ),
    ),
    { initialValue: { estado: 'cargando' } as Vista },
  );
  protected readonly items = computed(() => {
    const v = this.vista();
    return v.estado === 'listo' ? v.items : [];
  });

  // ---------- Detalle ----------
  protected readonly detalle = signal<Transferencia | null>(null);
  protected readonly cantidades = signal<Record<number, number>>({});
  protected readonly procesando = signal(false);
  protected readonly errorDetalle = signal<string | null>(null);

  protected readonly esOrigen = computed(() => this.detalle()?.sucursalOrigenId === this.ctx.activa()?.id);
  protected readonly esDestino = computed(() => this.detalle()?.sucursalDestinoId === this.ctx.activa()?.id);

  abrir(id: number): void {
    this.errorDetalle.set(null);
    this.api.obtener(id).subscribe({
      next: (t) => {
        this.detalle.set(t);
        const c: Record<number, number> = {};
        t.lineas.forEach((l) => (c[l.productoId] = Math.min(l.cantidadSolicitada, l.stockOrigen)));
        this.cantidades.set(c);
      },
      error: (e) => this.errorDetalle.set(mensajeError(e)),
    });
  }

  fijarCantidad(productoId: number, v: number): void {
    this.cantidades.update((c) => ({ ...c, [productoId]: Math.max(0, Math.floor(Number(v) || 0)) }));
  }

  enviar(): void {
    const t = this.detalle();
    if (!t) return;
    const items = Object.entries(this.cantidades()).map(([productoId, cantidad]) => ({ productoId: Number(productoId), cantidad }));
    this.ejecutar(this.api.enviar(t.id, items));
  }

  recibir(): void {
    const t = this.detalle();
    if (t) this.ejecutar(this.api.recibir(t.id));
  }

  cancelar(): void {
    const t = this.detalle();
    if (t && confirm(`¿Cancelar la transferencia ${t.numero}?`)) this.ejecutar(this.api.cancelar(t.id));
  }

  alCrear(t: Transferencia): void {
    this.nuevaAbierta.set(false);
    this.direccion.set(t.sucursalDestinoId === this.ctx.activa()?.id ? 'ENTRANTES' : 'SALIENTES');
    this.recarga.update((n) => n + 1);
    this.abrir(t.id);
  }

  refrescar(): void {
    this.recarga.update((n) => n + 1);
  }

  private ejecutar(op: ReturnType<TransferenciaService['recibir']>): void {
    this.procesando.set(true);
    this.errorDetalle.set(null);
    op.subscribe({
      next: (t) => {
        this.procesando.set(false);
        this.detalle.set(t);
        this.recarga.update((n) => n + 1);
      },
      error: (e) => {
        this.procesando.set(false);
        this.errorDetalle.set(mensajeError(e, 'No se pudo completar la operación.'));
      },
    });
  }
}
