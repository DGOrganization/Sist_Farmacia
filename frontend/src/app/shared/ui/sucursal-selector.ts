import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { SucursalContextService } from '../../core/services/sucursal-context.service';
import { Icon } from './icon';

/** Indicador permanente de la sucursal activa; selector si el usuario tiene varias. */
@Component({
  selector: 'app-sucursal-selector',
  imports: [Icon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @let activa = ctx.activa();
    <div class="sucursal" [class.fija]="!ctx.puedeCambiar()">
      <app-icon name="store" [size]="18" />
      @if (ctx.puedeCambiar()) {
        <label class="visually-hidden" for="sel-sucursal">Sucursal activa</label>
        <select id="sel-sucursal" [value]="activa?.id" (change)="cambiar($event)">
          @for (s of ctx.disponibles(); track s.id) {
            <option [value]="s.id" [selected]="s.id === activa?.id">{{ s.codigo }} · {{ s.nombre }}</option>
          }
        </select>
        <app-icon name="chevron-down" [size]="16" />
      } @else {
        <span><strong>{{ activa?.codigo }}</strong> · {{ activa?.nombre }}</span>
      }
    </div>
  `,
  styles: `
    .sucursal {
      position: relative; display: inline-flex; align-items: center; gap: var(--sp-2);
      height: 38px; padding: 0 var(--sp-3); border-radius: var(--radius-pill);
      background: var(--primary-soft); color: var(--primary); font-weight: 600; font-size: var(--fs-sm);
    }
    select {
      appearance: none; border: 0; background: transparent; color: inherit; font: inherit;
      padding-right: var(--sp-1); cursor: pointer; max-width: 240px;
    }
    select:focus-visible { outline: none; }
    .sucursal:focus-within { box-shadow: var(--focus-ring); }
    option { color: var(--text); background: var(--surface); }
  `,
})
export class SucursalSelector {
  protected readonly ctx = inject(SucursalContextService);

  cambiar(ev: Event): void {
    this.ctx.seleccionar(Number((ev.target as HTMLSelectElement).value));
  }
}
