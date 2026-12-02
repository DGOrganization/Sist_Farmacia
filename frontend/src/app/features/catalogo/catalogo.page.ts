import {
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  HostListener,
  computed,
  inject,
  signal,
  viewChild,
} from '@angular/core';
import { toObservable, toSignal } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { catchError, debounceTime, map, of, startWith, switchMap } from 'rxjs';
import { Pagina, mensajeError } from '../../core/models/api.models';
import { Alerta, CLASE_ALERTA, ETIQUETA_ALERTA, ProductoResumen } from '../../core/models/catalogo.models';
import { AuthService } from '../../core/services/auth.service';
import { CatalogoService } from '../../core/services/catalogo.service';
import { SucursalContextService } from '../../core/services/sucursal-context.service';
import { FechaCortaPipe } from '../../shared/pipes/fecha-corta.pipe';
import { MonedaPipe } from '../../shared/pipes/moneda.pipe';
import { EstadoVista } from '../../shared/ui/estado-vista';
import { Icon } from '../../shared/ui/icon';
import { StockBadge } from '../../shared/ui/stock-badge';
import { ProductoDetallePanel } from './producto-detalle';
import { ProductoFormDialog } from './producto-form.dialog';

type Resultado =
  | { estado: 'cargando' }
  | { estado: 'error'; mensaje: string }
  | { estado: 'listo'; pagina: Pagina<ProductoResumen> };

const TAMANO = 20;

@Component({
  selector: 'app-catalogo-page',
  imports: [FormsModule, Icon, StockBadge, EstadoVista, MonedaPipe, FechaCortaPipe, ProductoDetallePanel, ProductoFormDialog],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './catalogo.page.html',
  styleUrl: './catalogo.page.scss',
})
export class CatalogoPage {
  private readonly catalogo = inject(CatalogoService);
  protected readonly auth = inject(AuthService);
  protected readonly ctx = inject(SucursalContextService);

  protected readonly etiquetaAlerta = ETIQUETA_ALERTA;
  protected readonly claseAlerta = CLASE_ALERTA;
  protected readonly skeletons = Array.from({ length: 8 });

  private readonly buscador = viewChild.required<ElementRef<HTMLInputElement>>('buscador');

  // Filtros
  protected readonly q = signal('');
  protected readonly categoriaId = signal<number | null>(null);
  protected readonly alerta = signal<Alerta | null>(null);
  protected readonly pagina = signal(0);
  private readonly recarga = signal(0);

  // Selección y paneles
  protected readonly seleccion = signal(0);
  protected readonly detalleId = signal<number | null>(null);
  protected readonly formAbierto = signal<{ id: number | null } | null>(null);

  protected readonly categorias = toSignal(this.catalogo.categorias().pipe(catchError(() => of([]))), {
    initialValue: [],
  });

  private readonly sucursalId = computed(() => this.ctx.activa()?.id);

  protected readonly resumenAlertas = toSignal(
    toObservable(computed(() => ({ s: this.sucursalId(), r: this.recarga() }))).pipe(
      switchMap(() => this.catalogo.alertas().pipe(catchError(() => of(null)))),
    ),
    { initialValue: null },
  );

  private readonly filtros = computed(() => ({
    q: this.q(),
    categoriaId: this.categoriaId(),
    alerta: this.alerta(),
    pagina: this.pagina(),
    tamano: TAMANO,
    sucursal: this.sucursalId(),
    recarga: this.recarga(),
  }));

  protected readonly resultado = toSignal(
    toObservable(this.filtros).pipe(
      debounceTime(220),
      switchMap((f) =>
        this.catalogo.buscar(f).pipe(
          map((pagina): Resultado => ({ estado: 'listo', pagina })),
          catchError((e) => of<Resultado>({ estado: 'error', mensaje: mensajeError(e) })),
          startWith<Resultado>({ estado: 'cargando' }),
        ),
      ),
    ),
    { initialValue: { estado: 'cargando' } as Resultado },
  );

  protected readonly filas = computed(() => {
    const r = this.resultado();
    return r.estado === 'listo' ? r.pagina.contenido : [];
  });

  protected readonly totalPaginas = computed(() => {
    const r = this.resultado();
    return r.estado === 'listo' ? Math.max(1, Math.ceil(r.pagina.total / TAMANO)) : 1;
  });

  protected readonly total = computed(() => {
    const r = this.resultado();
    return r.estado === 'listo' ? r.pagina.total : 0;
  });

  protected readonly esAdmin = computed(() => this.auth.rol() === 'ADMIN');

  // ---------- Acciones ----------
  buscar(texto: string): void {
    this.q.set(texto);
    this.pagina.set(0);
    this.seleccion.set(0);
  }

  filtrarAlerta(a: Alerta | null): void {
    this.alerta.set(this.alerta() === a ? null : a);
    this.pagina.set(0);
    this.seleccion.set(0);
  }

  cambiarCategoria(id: string): void {
    this.categoriaId.set(id ? Number(id) : null);
    this.pagina.set(0);
  }

  irPagina(delta: number): void {
    const nueva = Math.min(Math.max(0, this.pagina() + delta), this.totalPaginas() - 1);
    this.pagina.set(nueva);
    this.seleccion.set(0);
  }

  abrir(p: ProductoResumen, indice: number): void {
    this.seleccion.set(indice);
    this.detalleId.set(p.id);
  }

  refrescar(): void {
    this.recarga.update((n) => n + 1);
  }

  alGuardarProducto(): void {
    this.formAbierto.set(null);
    this.refrescar();
  }

  // ---------- Atajos de teclado ----------
  @HostListener('document:keydown', ['$event'])
  atajos(ev: KeyboardEvent): void {
    const enInput = (ev.target as HTMLElement)?.tagName === 'INPUT' || (ev.target as HTMLElement)?.tagName === 'SELECT';
    if (this.formAbierto()) return;

    if ((ev.key === '/' && !enInput) || ev.key === 'F2') {
      ev.preventDefault();
      this.buscador().nativeElement.focus();
      this.buscador().nativeElement.select();
      return;
    }
    if (ev.key === 'Escape') {
      if (this.detalleId()) this.detalleId.set(null);
      else if (this.q()) this.buscar('');
      return;
    }
    const filas = this.filas();
    if (!filas.length || this.detalleId()) return;
    if (ev.key === 'ArrowDown') {
      ev.preventDefault();
      this.seleccion.update((i) => Math.min(i + 1, filas.length - 1));
      this.scrollSeleccion();
    } else if (ev.key === 'ArrowUp') {
      ev.preventDefault();
      this.seleccion.update((i) => Math.max(i - 1, 0));
      this.scrollSeleccion();
    } else if (ev.key === 'Enter') {
      ev.preventDefault();
      const p = filas[this.seleccion()];
      if (p) this.abrir(p, this.seleccion());
    } else if (ev.key === 'PageDown') {
      ev.preventDefault();
      this.irPagina(1);
    } else if (ev.key === 'PageUp') {
      ev.preventDefault();
      this.irPagina(-1);
    }
  }

  private scrollSeleccion(): void {
    queueMicrotask(() => document.querySelector('tr.selected')?.scrollIntoView({ block: 'nearest' }));
  }
}
