import { ChangeDetectionStrategy, Component, computed, inject, input, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { mensajeError } from '../../core/models/api.models';
import { DENOMINACIONES, ResumenTurno } from '../../core/models/caja.models';
import { CajaService } from '../../core/services/caja.service';
import { MonedaPipe } from '../../shared/pipes/moneda.pipe';
import { Icon } from '../../shared/ui/icon';

/** Cierre de turno (corte Z) con arqueo por denominaciones. */
@Component({
  selector: 'app-cierre-dialog',
  imports: [FormsModule, MonedaPipe, Icon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="dialog-backdrop" (click)="!enviando() && cerrar.emit()">
      <form class="dialog cierre" role="dialog" aria-modal="true" aria-labelledby="cierre-titulo" (ngSubmit)="confirmar()"
            (click)="$event.stopPropagation()" (keydown.escape)="cerrar.emit()">
        <div class="card-header">
          <h2 id="cierre-titulo">Cerrar turno · {{ resumen().turno.caja }}</h2>
          <button type="button" class="btn btn-ghost btn-icon" (click)="cerrar.emit()" aria-label="Cerrar"><app-icon name="x" /></button>
        </div>
        <div class="card-body cuerpo">
          <p class="muted text-sm">Cuente el efectivo físico de la gaveta. El sistema compara contra el efectivo esperado.</p>
          <div class="denominaciones">
            @for (d of denominaciones; track $index; let i = $index) {
              <label class="denom">
                <span class="et">{{ d.etiqueta }}</span>
                <input class="input num" type="number" min="0" step="1" [name]="'d' + i" [ngModel]="conteo()[i]"
                       (ngModelChange)="fijar(i, $event)" [attr.aria-label]="'Cantidad de ' + d.etiqueta" />
                <span class="sub num muted">{{ (conteo()[i] || 0) * d.valor | moneda }}</span>
              </label>
            }
          </div>
          @let c = calculo();
          <dl class="comparacion">
            <div><dt>Efectivo esperado</dt><dd class="num">{{ resumen().efectivoEsperado | moneda }}</dd></div>
            <div><dt>Efectivo contado</dt><dd class="num">{{ c.declarado | moneda }}</dd></div>
            <div class="dif" [class.ok]="c.diferencia === 0" [class.falta]="c.diferencia < 0" [class.sobra]="c.diferencia > 0">
              <dt>{{ c.diferencia === 0 ? 'Cuadra' : c.diferencia < 0 ? 'Faltante' : 'Sobrante' }}</dt>
              <dd class="num">{{ c.diferencia | moneda }}</dd>
            </div>
          </dl>
          <div class="field">
            <label for="obs">Observaciones {{ c.diferencia !== 0 ? '(obligatorio: explique la diferencia)' : '' }}</label>
            <textarea id="obs" name="obs" class="input" [(ngModel)]="observaciones" maxlength="500"></textarea>
          </div>
          @if (error(); as e) { <div class="alert alert-danger">{{ e }}</div> }
        </div>
        <div class="dialog-footer">
          <button type="button" class="btn btn-ghost" (click)="cerrar.emit()" [disabled]="enviando()">Cancelar</button>
          <button type="submit" class="btn btn-primary" [disabled]="enviando()">
            <app-icon name="lock" /> {{ enviando() ? 'Cerrando…' : 'Cerrar turno (corte Z)' }}
          </button>
        </div>
      </form>
    </div>
  `,
  styles: `
    .cierre { width: min(620px, 100%); }
    .cuerpo { display: flex; flex-direction: column; gap: var(--sp-4); }
    .denominaciones { display: grid; grid-template-columns: repeat(2, 1fr); gap: var(--sp-2) var(--sp-4); }
    .denom { display: grid; grid-template-columns: 80px 80px 1fr; align-items: center; gap: var(--sp-2); font-size: var(--fs-sm); }
    .denom .input { height: 34px; }
    .et { font-weight: 600; }
    .sub { text-align: right; }
    .comparacion { margin: 0; display: flex; flex-direction: column; gap: 4px; padding: var(--sp-3) var(--sp-4); background: var(--surface-2); border-radius: var(--radius-md); }
    .comparacion div { display: flex; justify-content: space-between; }
    dd { margin: 0; }
    .dif { font: 700 var(--fs-lg) var(--font-display); padding-top: 4px; }
    .ok { color: var(--success); } .falta { color: var(--danger); } .sobra { color: var(--warning); }
    @media (max-width: 560px) { .denominaciones { grid-template-columns: 1fr; } }
  `,
})
export class CierreDialog {
  private readonly cajas = inject(CajaService);
  readonly resumen = input.required<ResumenTurno>();
  readonly cerrar = output<void>();
  readonly cerrado = output<ResumenTurno>();

  protected readonly denominaciones = DENOMINACIONES;
  protected readonly conteo = signal<number[]>(DENOMINACIONES.map(() => 0));
  protected observaciones = '';
  protected readonly enviando = signal(false);
  protected readonly error = signal<string | null>(null);

  protected readonly calculo = computed(() => {
    const centavos = this.conteo().reduce((s, n, i) => s + Math.max(0, Math.floor(n || 0)) * Math.round(DENOMINACIONES[i].valor * 100), 0);
    const esperado = Math.round(this.resumen().efectivoEsperado * 100);
    return { declarado: centavos / 100, diferencia: (centavos - esperado) / 100 };
  });

  fijar(i: number, v: number): void {
    this.conteo.update((c) => c.map((x, j) => (j === i ? Number(v) || 0 : x)));
  }

  confirmar(): void {
    const c = this.calculo();
    if (c.diferencia !== 0 && this.observaciones.trim().length < 5) {
      this.error.set('Explique el faltante o sobrante en observaciones (mín. 5 caracteres).');
      return;
    }
    this.enviando.set(true);
    this.error.set(null);
    this.cajas.cerrar(this.resumen().turno.id, c.declarado, this.observaciones.trim() || null).subscribe({
      next: (r) => this.cerrado.emit(r),
      error: (e) => {
        this.enviando.set(false);
        this.error.set(mensajeError(e, 'No se pudo cerrar el turno.'));
      },
    });
  }
}
