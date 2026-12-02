import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { toObservable, toSignal } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { catchError, forkJoin, map, of, startWith, switchMap } from 'rxjs';
import { mensajeError } from '../../core/models/api.models';
import {
  Alcance, CajeroTotal, CorteCaja, FiltroReporte, InventarioValorizado, MetodoPagoTotal, ProductoTop,
  ResumenComparado, SucursalTotal, VentaDiaria,
} from '../../core/models/reporte.models';
import { ETIQUETA_METODO, MetodoPago } from '../../core/models/venta.models';
import { AuthService } from '../../core/services/auth.service';
import { ReporteService } from '../../core/services/reporte.service';
import { SucursalContextService } from '../../core/services/sucursal-context.service';
import { MonedaPipe } from '../../shared/pipes/moneda.pipe';
import { BarrasHorizontales, FilaBarra } from '../../shared/ui/barras-horizontales';
import { EstadoVista } from '../../shared/ui/estado-vista';
import { GraficoColumnas, PuntoColumna } from '../../shared/ui/grafico-columnas';
import { Icon } from '../../shared/ui/icon';

interface Datos {
  resumen: ResumenComparado;
  diarias: VentaDiaria[];
  metodos: MetodoPagoTotal[];
  top: ProductoTop[];
  cajeros: CajeroTotal[];
  sucursales: SucursalTotal[];
  inventario: InventarioValorizado[];
  cortes: CorteCaja[];
}
type Vista = { estado: 'cargando' } | { estado: 'error'; mensaje: string } | { estado: 'listo'; d: Datos };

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
  imports: [FormsModule, DatePipe, MonedaPipe, Icon, EstadoVista, GraficoColumnas, BarrasHorizontales],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './reportes.page.html',
  styleUrl: './reportes.page.scss',
})
export class ReportesPage {
  private readonly api = inject(ReporteService);
  protected readonly auth = inject(AuthService);
  protected readonly ctx = inject(SucursalContextService);

  protected readonly esAdmin = computed(() => this.auth.tieneRol('ADMIN'));
  protected readonly preset = signal<'7' | '30' | 'mes' | 'custom'>('30');
  protected readonly desde = signal(haceDias(29));
  protected readonly hasta = signal(isoLocal(new Date()));
  protected readonly alcance = signal<Alcance>('SUCURSAL');
  protected readonly ordenTop = signal<'TOTAL' | 'UNIDADES' | 'MARGEN'>('TOTAL');
  protected readonly verTablaDiaria = signal(false);
  private readonly recarga = signal(0);
  protected readonly descargando = signal(false);

  protected readonly formatoMoneda = (v: number) => MONEDA.format(v);
  protected readonly formatoEje = (v: number) => (v >= 10000 ? MONEDA_COMPACTA.format(v) : MONEDA.format(v).replace(/\.00$/, ''));

  private readonly filtro = computed<FiltroReporte>(() => ({ desde: this.desde(), hasta: this.hasta(), alcance: this.alcance() }));

  protected readonly vista = toSignal(
    toObservable(computed(() => ({ f: this.filtro(), o: this.ordenTop(), s: this.ctx.activa()?.id, r: this.recarga() }))).pipe(
      switchMap(({ f, o }) =>
        forkJoin({
          resumen: this.api.resumen(f),
          diarias: this.api.ventasDiarias(f),
          metodos: this.api.metodosPago(f),
          top: this.api.topProductos(f, o),
          cajeros: this.api.porCajero(f),
          sucursales: this.esAdmin() ? this.api.porSucursal(f) : of([] as SucursalTotal[]),
          inventario: this.api.inventario(f.alcance),
          cortes: this.api.cortes(f),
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

  protected readonly puntosDiarios = computed<PuntoColumna[]>(() =>
    (this.datos()?.diarias ?? []).map((d) => {
      const f = new Date(`${d.fecha}T00:00:00Z`);
      return { etiqueta: FECHA_CORTA.format(f), detalle: FECHA_LARGA.format(f), valor: Number(d.total), extra: `${d.ventas} ventas` };
    }),
  );

  protected readonly barrasMetodos = computed<FilaBarra[]>(() => {
    const m = this.datos()?.metodos ?? [];
    const total = m.reduce((s, x) => s + Number(x.total), 0);
    return m.map((x) => ({
      etiqueta: ETIQUETA_METODO[x.metodo as MetodoPago] ?? x.metodo,
      valor: Number(x.total),
      secundario: `${total ? Math.round((Number(x.total) / total) * 100) : 0} % · ${x.transacciones} pagos`,
    }));
  });

  protected readonly barrasSucursales = computed<FilaBarra[]>(() =>
    (this.datos()?.sucursales ?? []).map((s) => ({ etiqueta: s.nombre, valor: Number(s.total), secundario: `${s.ventas} ventas · ticket ${MONEDA.format(s.ticketPromedio)}` })),
  );

  protected readonly maxTop = computed(() => {
    const t = this.datos()?.top ?? [];
    const campo = this.ordenTop() === 'UNIDADES' ? 'unidades' : this.ordenTop() === 'MARGEN' ? 'margen' : 'total';
    return Math.max(1, ...t.map((x) => Number(x[campo])));
  });

  protected readonly cortesConDiferencia = computed(() => (this.datos()?.cortes ?? []).filter((c) => Number(c.diferencia) !== 0));

  // ---------- Acciones ----------
  usarPreset(p: '7' | '30' | 'mes'): void {
    this.preset.set(p);
    const hoy = new Date();
    this.hasta.set(isoLocal(hoy));
    if (p === '7') this.desde.set(haceDias(6));
    else if (p === '30') this.desde.set(haceDias(29));
    else this.desde.set(isoLocal(new Date(hoy.getFullYear(), hoy.getMonth(), 1)));
  }

  cambiarFecha(campo: 'desde' | 'hasta', valor: string): void {
    if (!valor) return;
    this.preset.set('custom');
    (campo === 'desde' ? this.desde : this.hasta).set(valor);
  }

  refrescar(): void {
    this.recarga.update((n) => n + 1);
  }

  /** Variación porcentual vs. período anterior; null si no hay base. */
  delta(actual: number, anterior: number): number | null {
    if (!anterior) return null;
    return Math.round(((actual - anterior) / anterior) * 1000) / 10;
  }

  valorTop(p: ProductoTop): number {
    return Number(this.ordenTop() === 'UNIDADES' ? p.unidades : this.ordenTop() === 'MARGEN' ? p.margen : p.total);
  }

  exportar(): void {
    this.descargando.set(true);
    const f = this.filtro();
    this.api.csv(f).subscribe({
      next: (blob) => {
        const url = URL.createObjectURL(blob);
        const a = document.createElement('a');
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
