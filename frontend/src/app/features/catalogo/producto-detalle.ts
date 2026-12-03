import { ChangeDetectionStrategy, Component, computed, inject, input, output, signal } from '@angular/core';
import { toObservable, toSignal } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { catchError, map, of, startWith, switchMap } from 'rxjs';
import { mensajeError } from '../../core/models/api.models';
import { CLASE_ALERTA, ETIQUETA_ALERTA, ProductoDetalle } from '../../core/models/catalogo.models';
import { AuthService } from '../../core/services/auth.service';
import { CatalogoService } from '../../core/services/catalogo.service';
import { FechaCortaPipe } from '../../shared/pipes/fecha-corta.pipe';
import { MonedaPipe } from '../../shared/pipes/moneda.pipe';
import { EstadoVista } from '../../shared/ui/estado-vista';
import { Icon } from '../../shared/ui/icon';
import { StockBadge } from '../../shared/ui/stock-badge';

type Estado = { estado: 'cargando' } | { estado: 'error'; mensaje: string } | { estado: 'listo'; d: ProductoDetalle };

/** Panel lateral con ficha del producto, lotes (orden FEFO) y existencias por sucursal. */
@Component({
  selector: 'app-producto-detalle',
  imports: [ReactiveFormsModule, Icon, StockBadge, EstadoVista, MonedaPipe, FechaCortaPipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './producto-detalle.html',
  styleUrl: './producto-detalle.scss',
})
export class ProductoDetallePanel {
  private readonly catalogo = inject(CatalogoService);
  private readonly auth = inject(AuthService);

  readonly productoId = input.required<number>();
  readonly cerrar = output<void>();
  readonly editar = output<void>();
  readonly cambioStock = output<void>();

  protected readonly etiquetaAlerta = ETIQUETA_ALERTA;
  protected readonly claseAlerta = CLASE_ALERTA;
  private readonly recarga = signal(0);

  protected readonly puedeIngresar = computed(() => this.auth.tieneRol('ADMIN', 'ENCARGADO'));
  protected readonly esAdmin = computed(() => this.auth.tieneRol('ADMIN'));

  protected readonly vista = toSignal(
    toObservable(computed(() => ({ id: this.productoId(), r: this.recarga() }))).pipe(
      switchMap(({ id }) =>
        this.catalogo.detalle(id).pipe(
          map((d): Estado => ({ estado: 'listo', d })),
          catchError((e) => of<Estado>({ estado: 'error', mensaje: mensajeError(e) })),
          startWith<Estado>({ estado: 'cargando' }),
        ),
      ),
    ),
    { initialValue: { estado: 'cargando' } as Estado },
  );

  protected readonly detalle = computed(() => {
    const v = this.vista();
    return v.estado === 'listo' ? v.d : null;
  });

  protected readonly maxExistencia = computed(() => {
    const v = this.vista();
    return v.estado === 'listo' ? Math.max(1, ...v.d.existencias.map((e) => e.existencia)) : 1;
  });

  // ---------- Ingreso de lote ----------
  protected readonly mostrarIngreso = signal(false);
  protected readonly guardando = signal(false);
  protected readonly errorIngreso = signal<string | null>(null);
  protected readonly ingreso = inject(FormBuilder).nonNullable.group({
    numeroLote: ['', [Validators.required, Validators.maxLength(40)]],
    fechaVencimiento: ['', Validators.required],
    cantidad: [1, [Validators.required, Validators.min(1)]],
    costoUnitario: [0, [Validators.required, Validators.min(0)]],
  });

  guardarLote(): void {
    if (this.ingreso.invalid) {
      this.ingreso.markAllAsTouched();
      return;
    }
    this.guardando.set(true);
    this.errorIngreso.set(null);
    this.catalogo.ingresarLote({ productoId: this.productoId(), ...this.ingreso.getRawValue() }).subscribe({
      next: () => {
        this.guardando.set(false);
        this.mostrarIngreso.set(false);
        this.ingreso.reset({ numeroLote: '', fechaVencimiento: '', cantidad: 1, costoUnitario: 0 });
        this.recarga.update((n) => n + 1);
        this.cambioStock.emit();
      },
      error: (e) => {
        this.guardando.set(false);
        this.errorIngreso.set(mensajeError(e, 'No se pudo ingresar el lote.'));
      },
    });
  }

  reintentar(): void {
    this.recarga.update((n) => n + 1);
  }

  claseVencimiento(dias: number): string {
    if (dias < 0) return 'badge badge-danger';
    if (dias <= 90) return 'badge badge-warning';
    return 'badge badge-success';
  }
}
