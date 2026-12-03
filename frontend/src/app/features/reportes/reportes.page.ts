import { ChangeDetectionStrategy, Component, Signal, computed, inject, signal } from '@angular/core';
import { DOCUMENT, DatePipe } from '@angular/common';
import { toObservable, toSignal } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { Observable, catchError, forkJoin, map, of, startWith, switchMap } from 'rxjs';
import { Sucursal } from '../../core/models/auth.models';
import { mensajeError } from '../../core/models/api.models';
import {
  CategoriaTotal, FiltroReporte, FranjaHoraria, InventarioValorizado, MetodoPagoTotal, PaginaReporte,
  ResumenComparado, SucursalTotal, TablaReporte, VentaDiaria,
} from '../../core/models/reporte.models';
import { ETIQUETA_METODO, MetodoPago } from '../../core/models/venta.models';
import { AuthService } from '../../core/services/auth.service';
import { ReporteService } from '../../core/services/reporte.service';
import { SucursalContextService } from '../../core/services/sucursal-context.service';
import { ThemeService } from '../../core/services/theme.service';
import { TransferenciaService } from '../../core/services/transferencia.service';
import { MonedaPipe } from '../../shared/pipes/moneda.pipe';
import { BarrasHorizontales, FilaBarra } from '../../shared/ui/barras-horizontales';
import { EstadoVista } from '../../shared/ui/estado-vista';
import { GraficoColumnas, PuntoColumna } from '../../shared/ui/grafico-columnas';
import { Icon } from '../../shared/ui/icon';
import { Paginador } from '../../shared/ui/paginador';

interface Datos {
  resumen: ResumenComparado;
  diarias: TablaReporte<VentaDiaria>;
  franjas: TablaReporte<FranjaHoraria>;
  metodos: TablaReporte<MetodoPagoTotal>;
  categorias: TablaReporte<CategoriaTotal>;
  sucursales: TablaReporte<SucursalTotal> | null;
  inventario: TablaReporte<InventarioValorizado>;
}
type Vista = { estado: 'cargando' } | { estado: 'error'; mensaje: string } | { estado: 'listo'; d: Datos };
type EstadoPagina<T> = { cargando: boolean; error?: string; pagina?: PaginaReporte<T> };

const MONEDA = new Intl.NumberFormat('es-SV', { style: 'currency', currency: 'USD' });
const MONEDA_COMPACTA = new Intl.NumberFormat('es-SV', { style: 'currency', currency: 'USD', notation: 'compact', maximumFractionDigits: 1 });
const FECHA_LARGA = new Intl.DateTimeFormat('es-SV', { weekday: 'short', day: '2-digit', month: 'short', year: 'numeric', timeZone: 'UTC' });
const FECHA_CORTA = new Intl.DateTimeFormat('es-SV', { day: '2-digit', month: 'short', timeZone: 'UTC' });

function isoLocal(d: Date): string {
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
}
function haceDias(n: number): string {
  const d = new Date();
  d.setDate(d.getDate() - n);
  return isoLocal(d);
}

@Component({
  selector: 'app-reportes-page',
  imports: [FormsModule, DatePipe, MonedaPipe, Icon, EstadoVista, GraficoColumnas, BarrasHorizontales, Paginador],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './reportes.page.html',
  styleUrl: './reportes.page.scss',
})
export class ReportesPage {
  private readonly api = inject(ReporteService);
  private readonly doc = inject(DOCUMENT);
  private readonly theme = inject(ThemeService);
  protected readonly auth = inject(AuthService);
  protected readonly ctx = inject(SucursalContextService);

  protected readonly esAdmin = computed(() => this.auth.tieneRol('ADMIN'));
  protected readonly etiquetaMetodo = ETIQUETA_METODO as Record<string, string>;

  // ---------- Filtros ----------
  protected readonly preset = signal<'hoy' | '7' | '30' | 'mes' | 'custom'>('30');
  protected readonly desde = signal(haceDias(29));
  protected readonly hasta = signal(isoLocal(new Date()));
  /** null = seguir la sucursal activa. */
  protected readonly sucursalSel = signal<number | 'TODAS' | null>(null);
  protected readonly ordenTop = signal<'TOTAL' | 'UNIDADES' | 'MARGEN'>('TOTAL');
  protected readonly soloDiferencias = signal(true);
  protected readonly verTabla = signal<Record<string, boolean>>({});
  private readonly recarga = signal(0);
  protected readonly descargando = signal(false);

  /** Sucursales elegibles: ADMIN todas (directorio); encargado, las asignadas. */
  protected readonly opcionesSucursal = toSignal(
    inject(TransferenciaService).directorio$.pipe(catchError(() => of([] as Sucursal[]))),
    { initialValue: [] as Sucursal[] },
  );
  protected readonly sucursalesElegibles = computed<Sucursal[]>(() =>
    this.esAdmin() ? this.opcionesSucursal() : this.ctx.disponibles(),
  );

  protected readonly filtro = computed<FiltroReporte>(() => ({
    desde: this.desde(),
    hasta: this.hasta(),
    sucursalId: this.sucursalSel() ?? this.ctx.activa()?.id ?? 0,
  }));
  protected readonly esCadena = computed(() => this.filtro().sucursalId === 'TODAS');
  protected readonly nombreAlcance = computed(() => {
    const s = this.filtro().sucursalId;
    if (s === 'TODAS') return 'Todas las sucursales';
    return this.sucursalesElegibles().find((x) => x.id === s)?.nombre ?? this.ctx.activa()?.nombre ?? '';
  });

  protected readonly formatoMoneda = (v: number) => MONEDA.format(v);
  protected readonly formatoEje = (v: number) => (v >= 10000 ? MONEDA_COMPACTA.format(v) : MONEDA.format(v).replace(/\.00$/, ''));

  // ---------- Datos principales ----------
  protected readonly vista = toSignal(
    toObservable(computed(() => ({ f: this.filtro(), r: this.recarga() }))).pipe(
      switchMap(({ f }) =>
        forkJoin({
          resumen: this.api.resumen(f),
          diarias: this.api.ventasDiarias(f),
          franjas: this.api.franjasHorarias(f),
          metodos: this.api.metodosPago(f),
          categorias: this.api.categorias(f),
          sucursales: f.sucursalId === 'TODAS' ? this.api.porSucursal(f) : of(null),
          inventario: this.api.inventario(f),
        }).pipe(
          map((d): Vista => ({ estado: 'listo', d })),
          catchError((e) => of<Vista>({ estado: 'error', mensaje: mensajeError(e) })),
          startWith<Vista>({ estado: 'cargando' }),
        ),
      ),
    ),
    { initialValue: { estado: 'cargando' } as Vista },
  );
  protected readonly datos = computed(() => {
    const v = this.vista();
    return v.estado === 'listo' ? v.d : null;
  });

  // ---------- Tablas paginadas ----------
  protected readonly pagTop = signal(0);
  protected readonly pagCajeros = signal(0);
  protected readonly pagCortes = signal(0);
  protected readonly pagVentas = signal(0);

  protected readonly top = this.paginada(
    computed(() => ({ f: this.filtro(), o: this.ordenTop(), p: this.pagTop(), r: this.recarga() })),
    ({ f, o, p }) => this.api.topProductos(f, o, p, 10),
  );
  protected readonly cajeros = this.paginada(
    computed(() => ({ f: this.filtro(), p: this.pagCajeros(), r: this.recarga() })),
    ({ f, p }) => this.api.porCajero(f, p, 8),
  );
  protected readonly cortes = this.paginada(
    computed(() => ({ f: this.filtro(), s: this.soloDiferencias(), p: this.pagCortes(), r: this.recarga() })),
    ({ f, s, p }) => this.api.cortes(f, s, p, 8),
  );
  protected readonly ventas = this.paginada(
    computed(() => ({ f: this.filtro(), p: this.pagVentas(), r: this.recarga() })),
    ({ f, p }) => this.api.ventas(f, p, 12),
  );

  private paginada<K, T>(clave: Signal<K>, fuente: (k: K) => Observable<PaginaReporte<T>>): Signal<EstadoPagina<T>> {
    return toSignal(
      toObservable(clave).pipe(
        switchMap((k) =>
          fuente(k).pipe(
            map((pagina): EstadoPagina<T> => ({ cargando: false, pagina })),
            catchError((e) => of<EstadoPagina<T>>({ cargando: false, error: mensajeError(e) })),
            startWith<EstadoPagina<T>>({ cargando: true }),
          ),
        ),
      ),
      { initialValue: { cargando: true } as EstadoPagina<T> },
    );
  }

  // ---------- Series para gráficos ----------
  protected readonly puntosDiarios = computed<PuntoColumna[]>(() =>
    (this.datos()?.diarias.filas ?? []).map((d) => {
      const f = new Date(`${d.fecha}T00:00:00Z`);
      return {
        etiqueta: FECHA_CORTA.format(f),
        detalle: FECHA_LARGA.format(f),
        valor: Number(d.neto),
        extra: `${d.ventas} ventas${Number(d.devuelto) > 0 ? ` · devuelto ${MONEDA.format(d.devuelto)}` : ''}`,
      };
    }),
  );

  /** Horas con ventas (recorta la madrugada vacía para no desperdiciar ancho). */
  protected readonly puntosFranjas = computed<PuntoColumna[]>(() => {
    const filas = this.datos()?.franjas.filas ?? [];
    const conVentas = filas.filter((f) => f.ventas > 0).map((f) => f.hora);
    const ini = conVentas.length ? Math.min(...conVentas) : 7;
    const fin = conVentas.length ? Math.max(...conVentas) : 20;
    return filas
      .filter((f) => f.hora >= ini && f.hora <= fin)
      .map((f) => ({
        etiqueta: `${String(f.hora).padStart(2, '0')} h`,
        detalle: `${String(f.hora).padStart(2, '0')}:00–${String(f.hora).padStart(2, '0')}:59`,
        valor: Number(f.total),
        extra: `${f.ventas} ventas · ticket ${MONEDA.format(f.ticketPromedio)}`,
      }));
  });
  protected readonly horaPico = computed(() => {
    const filas = this.datos()?.franjas.filas ?? [];
    return filas.reduce<FranjaHoraria | null>((m, f) => (!m || Number(f.total) > Number(m.total) ? f : m), null);
  });

  protected readonly barrasMetodos = computed<FilaBarra[]>(() => {
    const t = this.datos()?.metodos;
    const total = Number(t?.totales['total'] ?? 0);
    return (t?.filas ?? []).map((x) => ({
      etiqueta: ETIQUETA_METODO[x.metodo as MetodoPago] ?? x.metodo,
      valor: Number(x.total),
      secundario: `${total ? Math.round((Number(x.total) / total) * 100) : 0} % · ${x.transacciones} pagos`,
    }));
  });
  protected readonly barrasCategorias = computed<FilaBarra[]>(() =>
    (this.datos()?.categorias.filas ?? []).map((c) => ({ etiqueta: c.categoria, valor: Number(c.total), secundario: `${c.participacionPct} % · ${c.unidades} u.` })),
  );
  protected readonly barrasSucursales = computed<FilaBarra[]>(() =>
    (this.datos()?.sucursales?.filas ?? []).map((s) => ({ etiqueta: s.nombre, valor: Number(s.total), secundario: `${s.ventas} ventas · ticket ${MONEDA.format(s.ticketPromedio)}` })),
  );

  protected readonly maxTop = computed(() => {
    const t = this.top().pagina?.contenido ?? [];
    return Math.max(1, ...t.map((x) => this.valorTop(x)));
  });

  // ---------- Acciones ----------
  usarPreset(p: 'hoy' | '7' | '30' | 'mes'): void {
    this.preset.set(p);
    const hoy = new Date();
    this.hasta.set(isoLocal(hoy));
    this.desde.set(
      p === 'hoy' ? isoLocal(hoy) : p === '7' ? haceDias(6) : p === '30' ? haceDias(29) : isoLocal(new Date(hoy.getFullYear(), hoy.getMonth(), 1)),
    );
    this.reiniciarPaginas();
  }

  cambiarFecha(campo: 'desde' | 'hasta', valor: string): void {
    if (!valor) return;
    this.preset.set('custom');
    (campo === 'desde' ? this.desde : this.hasta).set(valor);
    this.reiniciarPaginas();
  }

  cambiarSucursal(valor: string): void {
    this.sucursalSel.set(valor === 'TODAS' ? 'TODAS' : Number(valor));
    this.reiniciarPaginas();
  }

  alternarTabla(clave: string): void {
    this.verTabla.update((v) => ({ ...v, [clave]: !v[clave] }));
  }

  private reiniciarPaginas(): void {
    this.pagTop.set(0);
    this.pagCajeros.set(0);
    this.pagCortes.set(0);
    this.pagVentas.set(0);
  }

  refrescar(): void {
    this.recarga.update((n) => n + 1);
  }

  /** Variación porcentual vs. período anterior; null si no hay base. */
  delta(actual: number, anterior: number): number | null {
    if (!anterior) return null;
    return Math.round(((actual - anterior) / anterior) * 1000) / 10;
  }

  valorTop(p: { unidades: number; total: number; margen: number }): number {
    return Number(this.ordenTop() === 'UNIDADES' ? p.unidades : this.ordenTop() === 'MARGEN' ? p.margen : p.total);
  }

  /**
   * Imprime el tablero: oculta navegación y controles (clase en <body>) y fuerza el tema claro
   * mientras dura la impresión; se restaura al terminar.
   */
  imprimir(): void {
    const body = this.doc.body;
    const html = this.doc.documentElement;
    const temaPrevio = html.getAttribute('data-theme');
    body.classList.add('imprimir-reporte');
    html.setAttribute('data-theme', 'light');
    const restaurar = () => {
      body.classList.remove('imprimir-reporte');
      html.setAttribute('data-theme', temaPrevio ?? this.theme.tema());
      this.doc.defaultView?.removeEventListener('afterprint', restaurar);
    };
    this.doc.defaultView?.addEventListener('afterprint', restaurar);
    this.doc.defaultView?.print();
  }

  exportar(): void {
    this.descargando.set(true);
    const f = this.filtro();
    this.api.csv(f).subscribe({
      next: (blob) => {
        const url = URL.createObjectURL(blob);
        const a = this.doc.createElement('a');
        a.href = url;
        a.download = `ventas_${f.desde}_${f.hasta}.csv`;
        a.click();
        URL.revokeObjectURL(url);
        this.descargando.set(false);
      },
      error: () => this.descargando.set(false),
    });
  }
}
