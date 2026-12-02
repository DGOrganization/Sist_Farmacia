import { ChangeDetectionStrategy, Component, input, output } from '@angular/core';
import { Icon } from './icon';

/** Bloque estándar para estados vacío y error (los estados de carga usan esqueletos). */
@Component({
  selector: 'app-estado-vista',
  imports: [Icon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="estado" [class.error]="tipo() === 'error'" role="status">
      <div class="icono"><app-icon [name]="icono()" [size]="28" /></div>
      <h3>{{ titulo() }}</h3>
      @if (mensaje()) {
        <p class="muted">{{ mensaje() }}</p>
      }
      @if (tipo() === 'error') {
        <button class="btn btn-secondary btn-sm" type="button" (click)="reintentar.emit()">
          <app-icon name="refresh-cw" [size]="16" /> Reintentar
        </button>
      }
      <ng-content />
    </div>
  `,
  styles: `
    .estado {
      display: flex; flex-direction: column; align-items: center; gap: var(--sp-2);
      padding: var(--sp-8) var(--sp-4); text-align: center;
    }
    .icono {
      display: grid; place-items: center; width: 56px; height: 56px; border-radius: 50%;
      background: var(--surface-2); color: var(--text-muted); margin-bottom: var(--sp-2);
    }
    .error .icono { background: var(--danger-soft); color: var(--danger); }
    p { max-width: 420px; }
  `,
})
export class EstadoVista {
  readonly tipo = input<'vacio' | 'error'>('vacio');
  readonly titulo = input.required<string>();
  readonly mensaje = input<string>('');
  readonly icono = input<string>('package-search');
  readonly reintentar = output<void>();
}
