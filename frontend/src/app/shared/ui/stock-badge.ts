import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';

/** Cantidad en stock con color semántico: rojo agotado, ámbar bajo mínimo, verde suficiente. */
@Component({
  selector: 'app-stock-badge',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<span class="badge num" [class]="clase()" [title]="titulo()">{{ cantidad() }}</span>`,
  styles: `:host { display: inline-flex; } .badge { min-width: 40px; justify-content: center; font-size: var(--fs-sm); height: 26px; }`,
})
export class StockBadge {
  readonly cantidad = input.required<number>();
  readonly minimo = input<number>(0);

  protected readonly clase = computed(() => {
    const c = this.cantidad();
    if (c <= 0) return 'badge badge-danger';
    if (c <= this.minimo()) return 'badge badge-warning';
    return 'badge badge-success';
  });

  protected readonly titulo = computed(() => {
    const c = this.cantidad();
    if (c <= 0) return 'Agotado';
    if (c <= this.minimo()) return `Stock bajo (mínimo ${this.minimo()})`;
    return 'Stock suficiente';
  });
}
