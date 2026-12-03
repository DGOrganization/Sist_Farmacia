import { ChangeDetectionStrategy, Component, computed, input, output } from '@angular/core';

/** Paginador compacto: «1–10 de 42» + anterior/siguiente. */
@Component({
  selector: 'app-paginador',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <nav class="paginador no-print" aria-label="Paginación">
      <span class="text-xs muted tabular">{{ desde() }}–{{ hasta() }} de {{ total() }}</span>
      <button type="button" class="btn btn-secondary btn-sm" [disabled]="pagina() === 0" (click)="cambiar.emit(pagina() - 1)">Anterior</button>
      <button type="button" class="btn btn-secondary btn-sm" [disabled]="hasta() >= total()" (click)="cambiar.emit(pagina() + 1)">Siguiente</button>
    </nav>
  `,
  styles: `.paginador { display: flex; align-items: center; justify-content: flex-end; gap: var(--sp-2); padding: var(--sp-3) var(--sp-4); }`,
})
export class Paginador {
  readonly pagina = input.required<number>();
  readonly tamano = input.required<number>();
  readonly total = input.required<number>();
  readonly cambiar = output<number>();
  protected readonly desde = computed(() => (this.total() === 0 ? 0 : this.pagina() * this.tamano() + 1));
  protected readonly hasta = computed(() => Math.min(this.total(), (this.pagina() + 1) * this.tamano()));
}
