import {
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  afterNextRender,
  computed,
  inject,
  input,
  signal,
  DestroyRef,
} from '@angular/core';

export interface PuntoColumna {
  etiqueta: string;
  /** Etiqueta larga para el tooltip (p. ej. fecha completa). */
  detalle: string;
  valor: number;
  /** Texto secundario del tooltip (p. ej. "18 ventas"). */
  extra?: string;
}

/**
 * Gráfico de columnas de una sola serie (SVG). Especificación de marcas:
 * columnas ≤ 24 px con extremo redondeado de 4 px y base recta, cuadrícula de 1 px recesiva,
 * etiqueta directa solo en el máximo, tooltip por columna (hover y foco) con área de impacto
 * de toda la banda. La tabla equivalente la ofrece la vista contenedora.
 */
@Component({
  selector: 'app-grafico-columnas',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="contenedor" [style.height.px]="alto()">
      <svg [attr.width]="ancho()" [attr.height]="alto()" role="img" [attr.aria-label]="titulo()">
        @for (t of geometria().ticks; track t.valor) {
          <line class="grid" [attr.x1]="m.izq" [attr.x2]="ancho() - m.der" [attr.y1]="t.y" [attr.y2]="t.y" />
          <text class="eje" [attr.x]="m.izq - 8" [attr.y]="t.y" text-anchor="end" dominant-baseline="middle">{{ t.texto }}</text>
        }
        @for (c of geometria().columnas; track $index; let i = $index) {
          <path class="col" [class.activa]="activa() === i" [attr.d]="c.path" />
          @if (c.etiquetaX) {
            <text class="eje" [attr.x]="c.cx" [attr.y]="alto() - 8" text-anchor="middle">{{ c.etiquetaX }}</text>
          }
          @if (c.esMax && c.valor > 0) {
            <text class="valor" [attr.x]="c.cx" [attr.y]="c.y - 6" text-anchor="middle">{{ formato()(c.valor) }}</text>
          }
          <rect class="hit" [attr.x]="c.bandaX" [attr.y]="m.sup" [attr.width]="c.bandaW" [attr.height]="geometria().altoUtil"
                tabindex="0" [attr.aria-label]="c.detalle + ': ' + formato()(c.valor)"
                (pointerenter)="activa.set(i)" (pointerleave)="activa.set(null)" (focus)="activa.set(i)" (blur)="activa.set(null)" />
        }
        <line class="base" [attr.x1]="m.izq" [attr.x2]="ancho() - m.der" [attr.y1]="geometria().base" [attr.y2]="geometria().base" />
      </svg>
      @if (tooltip(); as t) {
        <div class="tooltip" [style.left.px]="t.x" [style.top.px]="t.y" role="status">
          <strong class="num">{{ formato()(t.valor) }}</strong>
          <span>{{ t.detalle }}</span>
          @if (t.extra) { <span class="muted">{{ t.extra }}</span> }
        </div>
      }
    </div>
  `,
  styles: `
    :host { display: block; }
    .contenedor { position: relative; width: 100%; }
    svg { display: block; overflow: visible; }
    .grid { stroke: var(--chart-grid); stroke-width: 1; shape-rendering: crispEdges; }
    .base { stroke: var(--border-strong); stroke-width: 1; shape-rendering: crispEdges; }
    .eje { fill: var(--text-muted); font: 500 11px var(--font-ui); font-variant-numeric: tabular-nums; }
    .valor { fill: var(--text); font: 600 12px var(--font-ui); font-variant-numeric: tabular-nums; }
    .col { fill: var(--chart-1); transition: opacity 120ms; }
    .col.activa { opacity: 0.72; }
    .hit { fill: transparent; cursor: default; outline: none; }
    .hit:focus-visible { stroke: var(--primary); stroke-width: 2; }
    .tooltip {
      position: absolute; transform: translate(-50%, calc(-100% - 10px)); pointer-events: none; z-index: 2;
      display: flex; flex-direction: column; gap: 1px; padding: 6px 10px; white-space: nowrap;
      background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-sm); box-shadow: var(--shadow-md);
      font-size: var(--fs-xs); color: var(--text);
      strong { font-size: var(--fs-sm); }
    }
  `,
})
export class GraficoColumnas {
  readonly datos = input.required<PuntoColumna[]>();
  readonly formato = input<(v: number) => string>((v) => String(v));
  readonly formatoEje = input<(v: number) => string>((v) => String(v));
  readonly titulo = input<string>('Gráfico de columnas');
  readonly alto = input<number>(260);

  protected readonly m = { izq: 56, der: 8, sup: 20, inf: 28 };
  protected readonly ancho = signal(640);
  protected readonly activa = signal<number | null>(null);

  constructor() {
    const el = inject(ElementRef<HTMLElement>).nativeElement as HTMLElement;
    const destroyRef = inject(DestroyRef);
    afterNextRender(() => {
      const ro = new ResizeObserver((e) => this.ancho.set(Math.max(280, Math.floor(e[0].contentRect.width))));
      ro.observe(el);
      destroyRef.onDestroy(() => ro.disconnect());
    });
  }

  protected readonly geometria = computed(() => {
    const datos = this.datos();
    const ancho = this.ancho();
    const alto = this.alto();
    const { izq, der, sup, inf } = this.m;
    const altoUtil = alto - sup - inf;
    const base = sup + altoUtil;
    const maxDato = Math.max(0, ...datos.map((d) => d.valor));
    const { max, paso } = escalaLimpia(maxDato);
    const ticks = [];
    for (let v = 0; v <= max + 1e-9; v += paso) {
      ticks.push({ valor: v, y: base - (v / max) * altoUtil, texto: this.formatoEje()(v) });
    }
    const n = Math.max(1, datos.length);
    const banda = (ancho - izq - der) / n;
    const barW = Math.max(2, Math.min(24, banda - 2)); // ≤ 24 px y separación mínima de 2 px
    const cadaX = Math.ceil(n / Math.max(1, Math.floor((ancho - izq - der) / 64)));
    const iMax = datos.reduce((im, d, i) => (d.valor > datos[im].valor ? i : im), 0);
    const columnas = datos.map((d, i) => {
      const cx = izq + banda * i + banda / 2;
      const h = max === 0 ? 0 : (d.valor / max) * altoUtil;
      const y = base - h;
      return {
        ...d,
        cx,
        y,
        bandaX: izq + banda * i,
        bandaW: banda,
        esMax: i === iMax,
        // Etiquetas espaciadas; la última siempre, omitiendo la regular previa si quedaría encimada.
        etiquetaX: i === n - 1 || (i % cadaX === 0 && n - 1 - i >= cadaX * 0.75) ? d.etiqueta : '',
        path: columnaRedondeada(cx - barW / 2, y, barW, h, 4),
      };
    });
    return { ticks, columnas, altoUtil, base };
  });

  protected readonly tooltip = computed(() => {
    const i = this.activa();
    if (i === null) return null;
    const c = this.geometria().columnas[i];
    if (!c) return null;
    const x = Math.min(Math.max(c.cx, 70), this.ancho() - 70);
    return { x, y: Math.min(c.y, this.geometria().base - 4), valor: c.valor, detalle: c.detalle, extra: c.extra };
  });
}

/** Máximo y paso "redondos" (1, 2, 2.5, 5 × 10^n) con 4 divisiones. */
export function escalaLimpia(maximo: number): { max: number; paso: number } {
  if (maximo <= 0) return { max: 1, paso: 0.25 };
  const bruto = maximo / 4;
  const pot = Math.pow(10, Math.floor(Math.log10(bruto)));
  const paso = [1, 2, 2.5, 5, 10].map((f) => f * pot).find((p) => p >= bruto) ?? 10 * pot;
  return { max: paso * Math.ceil(maximo / paso), paso };
}

/** Rectángulo con esquinas superiores redondeadas (extremo de dato) y base recta. */
function columnaRedondeada(x: number, y: number, w: number, h: number, r: number): string {
  if (h <= 0) return '';
  const rr = Math.min(r, w / 2, h);
  return `M${x},${y + h}V${y + rr}Q${x},${y} ${x + rr},${y}H${x + w - rr}Q${x + w},${y} ${x + w},${y + rr}V${y + h}Z`;
}
