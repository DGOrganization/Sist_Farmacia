import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { toObservable, toSignal } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { catchError, map, of, startWith, switchMap } from 'rxjs';
import { mensajeError } from '../../core/models/api.models';
import { ETIQUETA_DOCUMENTO, ETIQUETA_METODO, MetodoPago, Venta, VentaResumen } from '../../core/models/venta.models';
import { AuthService } from '../../core/services/auth.service';
import { SucursalContextService } from '../../core/services/sucursal-context.service';
import { VentaService } from '../../core/services/venta.service';
import { MonedaPipe } from '../../shared/pipes/moneda.pipe';
import { EstadoVista } from '../../shared/ui/estado-vista';
import { Icon } from '../../shared/ui/icon';
import { Ticket } from '../pos/ticket';

type Estado = { estado: 'cargando' } | { estado: 'error'; mensaje: string } | { estado: 'listo'; ventas: VentaResumen[] };

function hoyLocal(): string {
  const d = new Date();
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
}

@Component({
  selector: 'app-ventas-page',
  imports: [FormsModule, DatePipe, MonedaPipe, Icon, EstadoVista, Ticket],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './ventas.page.html',
  styles: `
    .anulada td { color: var(--text-muted); text-decoration: line-through; }
    .anulada td:last-child, .anulada td:nth-child(6) { text-decoration: none; }
    .fila { cursor: pointer; }
    .resumen { display: flex; gap: var(--sp-5); color: var(--text-muted); font-size: var(--fs-sm); padding: var(--sp-3) var(--sp-5); border-top: 1px solid var(--border); strong { color: var(--text); } }
    .detalle { width: min(460px, 100%); }
    .detalle.ancho { width: min(640px, 100%); }
    .dev-tabla .input { width: 72px; height: 32px; }
    .dev-form { display: grid; grid-template-columns: 1fr 1fr; gap: var(--sp-3); }
    .dev-form .span2 { grid-column: span 2; }
    .estimado { display: flex; justify-content: space-between; font-weight: 700; padding: var(--sp-3) var(--sp-4); border-radius: var(--radius-md); background: var(--warning-soft); color: var(--warning); }
    .detalle .card-body { background: var(--surface-2); display: flex; flex-direction: column; gap: var(--sp-3); }
    .anular { display: flex; flex-direction: column; gap: var(--sp-2); }
  `,
})
export class VentasPage {
  private readonly ventasApi = inject(VentaService);
  protected readonly auth = inject(AuthService);
  protected readonly ctx = inject(SucursalContextService);
  protected readonly etiquetaDoc = ETIQUETA_DOCUMENTO;
  protected readonly etiquetaMetodo = ETIQUETA_METODO;
  protected readonly metodos: MetodoPago[] = ['EFECTIVO', 'TARJETA', 'TRANSFERENCIA'];

  protected readonly fecha = signal(hoyLocal());
  private readonly recarga = signal(0);
  protected readonly esSupervisor = computed(() => this.auth.tieneRol('ADMIN', 'ENCARGADO'));

  protected readonly vista = toSignal(
    toObservable(computed(() => ({ f: this.fecha(), s: this.ctx.activa()?.id, r: this.recarga() }))).pipe(
      switchMap(({ f }) =>
        this.ventasApi.listar({ fecha: f }).pipe(
          map((ventas): Estado => ({ estado: 'listo', ventas })),
          catchError((e) => of<Estado>({ estado: 'error', mensaje: mensajeError(e) })),
          startWith<Estado>({ estado: 'cargando' }),
        ),
      ),
    ),
    { initialValue: { estado: 'cargando' } as Estado },
  );

  protected readonly ventas = computed(() => {
    const v = this.vista();
    return v.estado === 'listo' ? v.ventas : [];
  });
  protected readonly resumen = computed(() => {
    const ok = this.ventas().filter((v) => v.estado === 'COMPLETADA');
    const devuelto = ok.reduce((s, v) => s + Number(v.totalDevuelto || 0), 0);
    const total = ok.reduce((s, v) => s + Number(v.total), 0);
    return { cantidad: ok.length, total, devuelto, neto: total - devuelto, anuladas: this.ventas().length - ok.length };
  });

  protected readonly seleccionada = signal<Venta | null>(null);
  protected readonly motivo = signal('');
  protected readonly procesando = signal(false);
  protected readonly errorDetalle = signal<string | null>(null);

  // ---------- Devolución ----------
  protected readonly modoDevolucion = signal(false);
  protected readonly cantDev = signal<Record<number, number>>({});
  protected readonly aptoDev = signal<Record<number, boolean>>({});
  protected readonly motivoDev = signal('');
  protected readonly metodoDev = signal<MetodoPago>('EFECTIVO');
  protected refDev = '';

  /** Estimación del reembolso (el servidor calcula el monto exacto prorrateado por lote). */
  protected readonly estimadoDev = computed(() => {
    const v = this.seleccionada();
    if (!v) return 0;
    const c = this.cantDev();
    return v.lineas.reduce((s, l) => s + (Number(l.total) / l.cantidad) * (c[l.productoId] ?? 0), 0);
  });
  protected readonly unidadesDev = computed(() => Object.values(this.cantDev()).reduce((s, n) => s + (n || 0), 0));

  iniciarDevolucion(v: Venta): void {
    const cant: Record<number, number> = {};
    const apto: Record<number, boolean> = {};
    v.lineas.forEach((l) => {
      cant[l.productoId] = 0;
      apto[l.productoId] = true;
    });
    this.cantDev.set(cant);
    this.aptoDev.set(apto);
    this.motivoDev.set('');
    this.refDev = '';
    // Por defecto se reembolsa por el mismo medio con que se cobró.
    const metodos = v.pagos.map((p) => p.metodo);
    this.metodoDev.set(metodos.includes('EFECTIVO') ? 'EFECTIVO' : metodos[0] ?? 'EFECTIVO');
    this.errorDetalle.set(null);
    this.modoDevolucion.set(true);
  }

  fijarCantDev(productoId: number, max: number, valor: number): void {
    const n = Math.min(Math.max(0, Math.floor(Number(valor) || 0)), max);
    this.cantDev.update((c) => ({ ...c, [productoId]: n }));
  }

  fijarApto(productoId: number, apto: boolean): void {
    this.aptoDev.update((a) => ({ ...a, [productoId]: apto }));
  }

  registrarDevolucion(): void {
    const v = this.seleccionada();
    if (!v) return;
    const items = Object.entries(this.cantDev())
      .filter(([, n]) => n > 0)
      .map(([id, n]) => ({ productoId: Number(id), cantidad: n, reintegrar: this.aptoDev()[Number(id)] ?? true }));
    if (!items.length) {
      this.errorDetalle.set('Indique al menos una unidad a devolver.');
      return;
    }
    if (this.motivoDev().trim().length < 5) {
      this.errorDetalle.set('Indique el motivo de la devolución (mínimo 5 caracteres).');
      return;
    }
    this.procesando.set(true);
    this.errorDetalle.set(null);
    this.ventasApi
      .devolver(v.id, { motivo: this.motivoDev().trim(), metodoReembolso: this.metodoDev(), referencia: this.refDev.trim() || null, items })
      .subscribe({
        next: (actualizada) => {
          this.procesando.set(false);
          this.modoDevolucion.set(false);
          this.seleccionada.set(actualizada);
          this.recarga.update((n) => n + 1);
        },
        error: (e) => {
          this.procesando.set(false);
          this.errorDetalle.set(mensajeError(e, 'No se pudo registrar la devolución.'));
        },
      });
  }

  abrir(id: number): void {
    this.errorDetalle.set(null);
    this.modoDevolucion.set(false);
    this.motivo.set('');
    this.ventasApi.obtener(id).subscribe({
      next: (v) => this.seleccionada.set(v),
      error: (e) => this.errorDetalle.set(mensajeError(e)),
    });
  }

  anular(): void {
    const v = this.seleccionada();
    if (!v || this.motivo().trim().length < 5) {
      this.errorDetalle.set('Indique un motivo (mínimo 5 caracteres).');
      return;
    }
    this.procesando.set(true);
    this.ventasApi.anular(v.id, this.motivo().trim()).subscribe({
      next: (anulada) => {
        this.procesando.set(false);
        this.seleccionada.set(anulada);
        this.recarga.update((n) => n + 1);
      },
      error: (e) => {
        this.procesando.set(false);
        this.errorDetalle.set(mensajeError(e, 'No se pudo anular la venta.'));
      },
    });
  }

  refrescar(): void {
    this.recarga.update((n) => n + 1);
  }

  imprimir(): void {
    window.print();
  }
}
