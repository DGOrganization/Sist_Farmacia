import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';

export interface FilaBarra {
  etiqueta: string;
  valor: number;
  /** Texto a la derecha del valor (p. ej. "38 %" o "412 ventas"). */
  secundario?: string;
}

/**
 * Barras horizontales de una sola serie (HTML/CSS). Barras de 14 px con extremo redondeado de 4 px
 * y base recta; el valor va en el extremo, en color de texto (nunca en el color de la serie).
 */
@Component({
  selector: 'app-barras-horizontales',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <ul class="barras" [attr.aria-label]="titulo()">
      @for (f of filas(); track f.etiqueta) {
        <li [title]="f.etiqueta + ': ' + formato()(f.valor) + (f.secundario ? ' · ' + f.secundario : '')">
          <span class="etiqueta">{{ f.etiqueta }}</span>
          <span class="pista"><span class="barra" [style.width.%]="f.pct"></span></span>
          <span class="valor num">{{ formato()(f.valor) }}
            @if (f.secundario) { <small class="muted">{{ f.secundario }}</small> }
          </span>
        </li>
      }
    </ul>
  `,
  styles: `
    .barras { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: var(--sp-3); }
    li { display: grid; grid-template-columns: minmax(90px, 160px) 1fr auto; align-items: center; gap: var(--sp-3); font-size: var(--fs-sm); }
    .etiqueta { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; color: var(--text); }
    .pista { height: 14px; }
    .barra { display: block; height: 100%; min-width: 2px; background: var(--chart-1); border-radius: 0 4px 4px 0; }
    li:hover .barra { opacity: 0.75; }
    .valor { font-weight: 600; text-align: right; min-width: 96px; small { display: block; font-weight: 400; font-size: var(--fs-xs); } }
  `,
})
export class BarrasHorizontales {
  readonly datos = input.required<FilaBarra[]>();
  readonly formato = input<(v: number) => string>((v) => String(v));
  readonly titulo = input<string>('Gráfico de barras');

  protected readonly filas = computed(() => {
    const d = this.datos();
    const max = Math.max(0, ...d.map((x) => x.valor));
    return d.map((x) => ({ ...x, pct: max > 0 ? (x.valor / max) * 100 : 0 }));
  });
}
