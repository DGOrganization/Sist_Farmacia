import { ChangeDetectionStrategy, Component, computed, inject, output, signal } from '@angular/core';
import { toObservable, toSignal } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { catchError, debounceTime, map, of, switchMap } from 'rxjs';
import { mensajeError } from '../../core/models/api.models';
import { ProductoResumen } from '../../core/models/catalogo.models';
import { Transferencia } from '../../core/models/transferencia.models';
import { CatalogoService } from '../../core/services/catalogo.service';
import { SucursalContextService } from '../../core/services/sucursal-context.service';
import { TransferenciaService } from '../../core/services/transferencia.service';
import { Icon } from '../../shared/ui/icon';

interface LineaNueva {
  producto: ProductoResumen;
  cantidad: number;
  disponibleOrigen: number | null;
}

@Component({
  selector: 'app-nueva-transferencia-dialog',
  imports: [FormsModule, Icon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './nueva-transferencia.dialog.html',
  styles: `
    .nueva { width: min(720px, 100%); }
    .cuerpo { display: flex; flex-direction: column; gap: var(--sp-4); }
    .modo { display: grid; grid-template-columns: 1fr 1fr; gap: var(--sp-2); }
    .modo button { justify-content: flex-start; height: auto; padding: var(--sp-3); text-align: left; white-space: normal; flex-direction: column; align-items: flex-start; gap: 2px; font-weight: 500; }
    .modo button.activo { border-color: var(--primary); background: var(--primary-soft); color: var(--primary); }
    .buscar { position: relative; }
    .sugerencias { position: absolute; z-index: 5; left: 0; right: 0; top: 100%; margin-top: 4px; background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-md); box-shadow: var(--shadow-md); max-height: 240px; overflow: auto; }
    .sugerencias button { display: flex; justify-content: space-between; width: 100%; padding: var(--sp-2) var(--sp-3); border: 0; background: none; color: var(--text); font: inherit; text-align: left; cursor: pointer; }
    .sugerencias button:hover { background: var(--surface-hover); }
    td .input { width: 90px; height: 32px; }
  `,
})
export class NuevaTransferenciaDialog {
  private readonly api = inject(TransferenciaService);
  private readonly catalogo = inject(CatalogoService);
  protected readonly ctx = inject(SucursalContextService);

  readonly cerrar = output<void>();
  readonly creada = output<Transferencia>();

  protected readonly modo = signal<'SOLICITAR' | 'ENVIAR'>('SOLICITAR');
  protected readonly otraSucursalId = signal<number | null>(null);
  protected readonly q = signal('');
  protected readonly lineas = signal<LineaNueva[]>([]);
  protected observaciones = '';
  protected readonly enviando = signal(false);
  protected readonly error = signal<string | null>(null);

  protected readonly otras = toSignal(
    this.api.directorio$.pipe(
      map((l) => l.filter((s) => s.id !== this.ctx.activa()?.id)),
      catchError(() => of([])),
    ),
    { initialValue: [] },
  );

  protected readonly sugerencias = toSignal(
    toObservable(this.q).pipe(
      debounceTime(200),
      switchMap((q) =>
        q.trim().length < 2
          ? of([] as ProductoResumen[])
          : this.catalogo.buscar({ q, tamano: 8 }).pipe(map((p) => p.contenido), catchError(() => of([]))),
      ),
    ),
    { initialValue: [] as ProductoResumen[] },
  );

  protected readonly origenId = computed(() => (this.modo() === 'ENVIAR' ? this.ctx.activa()?.id ?? null : this.otraSucursalId()));
  protected readonly destinoId = computed(() => (this.modo() === 'ENVIAR' ? this.otraSucursalId() : this.ctx.activa()?.id ?? null));

  agregar(p: ProductoResumen): void {
    this.q.set('');
    if (this.lineas().some((l) => l.producto.id === p.id)) return;
    this.lineas.update((ls) => [...ls, { producto: p, cantidad: 1, disponibleOrigen: null }]);
    this.actualizarDisponible(p.id);
  }

  cambiarModo(m: 'SOLICITAR' | 'ENVIAR'): void {
    this.modo.set(m);
    this.lineas().forEach((l) => this.actualizarDisponible(l.producto.id));
  }

  cambiarSucursal(id: string): void {
    this.otraSucursalId.set(id ? Number(id) : null);
    this.lineas().forEach((l) => this.actualizarDisponible(l.producto.id));
  }

  /** Stock disponible en la sucursal de origen (para orientar la cantidad solicitada). */
  private actualizarDisponible(productoId: number): void {
    const origen = this.origenId();
    if (!origen) return;
    this.catalogo.existencias(productoId).subscribe((ex) => {
      const disp = ex.find((e) => e.sucursalId === origen)?.existencia ?? 0;
      this.lineas.update((ls) => ls.map((l) => (l.producto.id === productoId ? { ...l, disponibleOrigen: disp } : l)));
    });
  }

  fijarCantidad(i: number, v: number): void {
    this.lineas.update((ls) => ls.map((l, j) => (j === i ? { ...l, cantidad: Math.max(1, Math.floor(Number(v) || 1)) } : l)));
  }

  quitar(i: number): void {
    this.lineas.update((ls) => ls.filter((_, j) => j !== i));
  }

  crear(): void {
    const origen = this.origenId();
    const destino = this.destinoId();
    if (!origen || !destino) {
      this.error.set('Seleccione la otra sucursal.');
      return;
    }
    if (!this.lineas().length) {
      this.error.set('Agregue al menos un producto.');
      return;
    }
    this.enviando.set(true);
    this.error.set(null);
    this.api
      .crear({
        sucursalOrigenId: origen,
        sucursalDestinoId: destino,
        items: this.lineas().map((l) => ({ productoId: l.producto.id, cantidad: l.cantidad })),
        observaciones: this.observaciones.trim() || null,
      })
      .subscribe({
        next: (t) => this.creada.emit(t),
        error: (e) => {
          this.enviando.set(false);
          this.error.set(mensajeError(e, 'No se pudo crear la transferencia.'));
        },
      });
  }
}
