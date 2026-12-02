import { ChangeDetectionStrategy, Component, OnInit, inject, input, output, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Observable, catchError, of } from 'rxjs';
import { mensajeError } from '../../core/models/api.models';
import { ProductoRequest } from '../../core/models/catalogo.models';
import { CatalogoService } from '../../core/services/catalogo.service';
import { Icon } from '../../shared/ui/icon';

/** Alta/edición de producto del catálogo global (solo ADMIN; el backend lo valida). */
@Component({
  selector: 'app-producto-form-dialog',
  imports: [ReactiveFormsModule, Icon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="dialog-backdrop" (click)="cerrar.emit()">
      <form class="dialog" role="dialog" aria-modal="true" aria-labelledby="pf-titulo" [formGroup]="form"
            (ngSubmit)="guardar()" (click)="$event.stopPropagation()" (keydown.escape)="cerrar.emit()">
        <div class="card-header">
          <h2 id="pf-titulo">{{ productoId() ? 'Editar producto' : 'Nuevo producto' }}</h2>
          <button type="button" class="btn btn-ghost btn-icon" (click)="cerrar.emit()" aria-label="Cerrar">
            <app-icon name="x" />
          </button>
        </div>
        <div class="card-body grid">
          @if (error(); as e) { <div class="alert alert-danger span2">{{ e }}</div> }
          <div class="field span2">
            <label for="pf-nombre">Nombre comercial *</label>
            <input id="pf-nombre" class="input" formControlName="nombreComercial" />
          </div>
          <div class="field"><label for="pf-sku">SKU *</label><input id="pf-sku" class="input" formControlName="sku" /></div>
          <div class="field"><label for="pf-barras">Código de barras</label>
            <input id="pf-barras" class="input" inputmode="numeric" formControlName="codigoBarras" /></div>
          <div class="field"><label for="pf-activo">Principio activo</label>
            <input id="pf-activo" class="input" formControlName="principioActivo" /></div>
          <div class="field"><label for="pf-conc">Concentración</label>
            <input id="pf-conc" class="input" formControlName="concentracion" placeholder="500 mg" /></div>
          <div class="field"><label for="pf-forma">Forma farmacéutica</label>
            <input id="pf-forma" class="input" formControlName="formaFarmaceutica" placeholder="Tableta" /></div>
          <div class="field"><label for="pf-pres">Presentación</label>
            <input id="pf-pres" class="input" formControlName="presentacion" placeholder="Caja x 30" /></div>
          <div class="field"><label for="pf-cat">Categoría</label>
            <select id="pf-cat" class="select" formControlName="categoriaId">
              <option [ngValue]="null">—</option>
              @for (c of categorias(); track c.id) { <option [ngValue]="c.id">{{ c.nombre }}</option> }
            </select></div>
          <div class="field"><label for="pf-lab">Laboratorio</label>
            <select id="pf-lab" class="select" formControlName="laboratorioId">
              <option [ngValue]="null">—</option>
              @for (l of laboratorios(); track l.id) { <option [ngValue]="l.id">{{ l.nombre }}</option> }
            </select></div>
          <div class="field"><label for="pf-precio">Precio venta (IVA incl.) *</label>
            <input id="pf-precio" class="input num" type="number" step="0.01" min="0" formControlName="precioVenta" /></div>
          <div class="field"><label for="pf-costo">Costo referencia *</label>
            <input id="pf-costo" class="input num" type="number" step="0.01" min="0" formControlName="costoReferencia" /></div>
          <div class="field"><label for="pf-iva">IVA % *</label>
            <input id="pf-iva" class="input num" type="number" step="0.01" min="0" formControlName="impuestoPct" /></div>
          <div class="field"><label for="pf-min">Stock mínimo *</label>
            <input id="pf-min" class="input num" type="number" min="0" formControlName="stockMinimo" /></div>
          <label class="check"><input type="checkbox" formControlName="requiereReceta" /> Requiere receta</label>
          <label class="check"><input type="checkbox" formControlName="controlado" /> Medicamento controlado</label>
        </div>
        <div class="dialog-footer">
          <button type="button" class="btn btn-ghost" (click)="cerrar.emit()">Cancelar</button>
          <button type="submit" class="btn btn-primary" [disabled]="guardando()">
            {{ guardando() ? 'Guardando…' : 'Guardar' }}
          </button>
        </div>
      </form>
    </div>
  `,
  styles: `
    .dialog { width: min(680px, 100%); }
    .grid { display: grid; grid-template-columns: 1fr 1fr; gap: var(--sp-3) var(--sp-4); }
    .span2 { grid-column: span 2; }
    .check { display: flex; gap: var(--sp-2); align-items: center; font-size: var(--fs-sm); }
    @media (max-width: 560px) { .grid { grid-template-columns: 1fr; } .span2 { grid-column: auto; } }
  `,
})
export class ProductoFormDialog implements OnInit {
  private readonly catalogo = inject(CatalogoService);

  readonly productoId = input<number | null>(null);
  readonly cerrar = output<void>();
  readonly guardado = output<void>();

  protected readonly guardando = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly categorias = toSignal(this.catalogo.categorias().pipe(catchError(() => of([]))), { initialValue: [] });
  protected readonly laboratorios = toSignal(this.catalogo.laboratorios().pipe(catchError(() => of([]))), { initialValue: [] });

  protected readonly form = inject(FormBuilder).group({
    sku: ['', [Validators.required, Validators.maxLength(30), Validators.pattern(/^[A-Za-z0-9-]+$/)]],
    codigoBarras: ['', [Validators.maxLength(30), Validators.pattern(/^\d*$/)]],
    nombreComercial: ['', [Validators.required, Validators.maxLength(150)]],
    principioActivo: [''],
    concentracion: [''],
    formaFarmaceutica: [''],
    presentacion: [''],
    categoriaId: [null as number | null],
    laboratorioId: [null as number | null],
    precioVenta: [0, [Validators.required, Validators.min(0)]],
    costoReferencia: [0, [Validators.required, Validators.min(0)]],
    impuestoPct: [13, [Validators.required, Validators.min(0)]],
    requiereReceta: [false],
    controlado: [false],
    stockMinimo: [10, [Validators.required, Validators.min(0)]],
  });

  ngOnInit(): void {
    const id = this.productoId();
    if (!id) return;
    this.catalogo.detalle(id).subscribe({
      next: (d) =>
        this.form.patchValue({
          ...d.producto,
          codigoBarras: d.producto.codigoBarras ?? '',
          categoriaId: d.categoriaId ?? null,
          laboratorioId: d.laboratorioId ?? null,
          costoReferencia: d.costoReferencia ?? 0,
        }),
      error: (e) => this.error.set(mensajeError(e)),
    });
  }

  guardar(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      this.error.set('Revise los campos obligatorios (*) y los formatos.');
      return;
    }
    this.guardando.set(true);
    this.error.set(null);
    const datos = this.form.getRawValue() as unknown as ProductoRequest;
    const id = this.productoId();
    const op: Observable<unknown> = id ? this.catalogo.actualizar(id, datos) : this.catalogo.crear(datos);
    op.subscribe({
      next: () => this.guardado.emit(),
      error: (e) => {
        this.guardando.set(false);
        this.error.set(mensajeError(e, 'No se pudo guardar el producto.'));
      },
    });
  }
}
