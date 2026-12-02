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
import { DatePipe } from '@angular/common';
import { toObservable, toSignal } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { catchError, debounceTime, map, of, startWith, switchMap } from 'rxjs';
import { mensajeError } from '../../core/models/api.models';
import { Turno } from '../../core/models/caja.models';
import { ProductoResumen } from '../../core/models/catalogo.models';
import { Venta } from '../../core/models/venta.models';
import { CajaService } from '../../core/services/caja.service';
import { CatalogoService } from '../../core/services/catalogo.service';
import { VentaService } from '../../core/services/venta.service';
import { SucursalContextService } from '../../core/services/sucursal-context.service';
import { MonedaPipe } from '../../shared/pipes/moneda.pipe';
import { EstadoVista } from '../../shared/ui/estado-vista';
import { Icon } from '../../shared/ui/icon';
import { StockBadge } from '../../shared/ui/stock-badge';
import { AperturaTurno } from './apertura-turno';
import { CarritoStore } from './carrito.store';
import { CobroDialog } from './cobro.dialog';
import { Ticket } from './ticket';

type EstadoTurno = { estado: 'cargando' } | { estado: 'error'; mensaje: string } | { estado: 'listo'; turno: Turno | null };
type EstadoBusqueda =
  | { estado: 'inactivo' }
  | { estado: 'cargando' }
  | { estado: 'error'; mensaje: string }
  | { estado: 'listo'; items: ProductoResumen[] };

const ES_CODIGO = /^\d{6,}$|^[A-Z]{2,}-\d+$/i;

@Component({
  selector: 'app-pos-page',
  imports: [FormsModule, DatePipe, Icon, MonedaPipe, StockBadge, EstadoVista, AperturaTurno, CobroDialog, Ticket],
  providers: [CarritoStore],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './pos.page.html',
  styleUrl: './pos.page.scss',
})
export class PosPage {
  private readonly catalogo = inject(CatalogoService);
  private readonly cajas = inject(CajaService);
  protected readonly ctx = inject(SucursalContextService);
  protected readonly carrito = inject(CarritoStore);
  private readonly ventasApi = inject(VentaService);

  /** Descuento máximo por línea definido en el servidor (app.ventas.descuento-max-pct). */
  protected readonly descuentoMax = toSignal(
    this.ventasApi.parametros$.pipe(
      map((p) => Number(p.descuentoMaxPct)),
      catchError(() => of(0)),
    ),
    { initialValue: 0 },
  );
  protected readonly descuentoEditando = signal<number | null>(null);

  private readonly buscador = viewChild<ElementRef<HTMLInputElement>>('buscador');

  protected readonly q = signal('');
  protected readonly resultadoSel = signal(0);
  protected readonly aviso = signal<{ tipo: 'error' | 'ok'; texto: string } | null>(null);
  protected readonly cobrando = signal(false);
  protected readonly ultimaVenta = signal<Venta | null>(null);
  private readonly recargaTurno = signal(0);
  private avisoTimer?: ReturnType<typeof setTimeout>;

  // ---------- Turno ----------
  protected readonly turno = toSignal(
    toObservable(computed(() => ({ s: this.ctx.activa()?.id, r: this.recargaTurno() }))).pipe(
      switchMap(() =>
        this.cajas.turnoActual().pipe(
          map((turno): EstadoTurno => ({ estado: 'listo', turno })),
          catchError((e) => of<EstadoTurno>({ estado: 'error', mensaje: mensajeError(e) })),
          startWith<EstadoTurno>({ estado: 'cargando' }),
        ),
      ),
    ),
    { initialValue: { estado: 'cargando' } as EstadoTurno },
  );
  protected readonly turnoAbierto = computed(() => {
    const t = this.turno();
    return t.estado === 'listo' ? t.turno : null;
  });

  // ---------- Búsqueda ----------
  protected readonly busqueda = toSignal(
    toObservable(computed(() => ({ q: this.q().trim(), s: this.ctx.activa()?.id }))).pipe(
      debounceTime(180),
      switchMap(({ q }) => {
        if (q.length < 2) return of<EstadoBusqueda>({ estado: 'inactivo' });
        return this.catalogo.buscar({ q, tamano: 8 }).pipe(
          map((p): EstadoBusqueda => ({ estado: 'listo', items: p.contenido })),
          catchError((e) => of<EstadoBusqueda>({ estado: 'error', mensaje: mensajeError(e) })),
          startWith<EstadoBusqueda>({ estado: 'cargando' }),
        );
      }),
    ),
    { initialValue: { estado: 'inactivo' } as EstadoBusqueda },
  );
  protected readonly resultados = computed(() => {
    const b = this.busqueda();
    return b.estado === 'listo' ? b.items : [];
  });

  protected readonly puedeCobrar = computed(
    () => !this.carrito.vacio() && this.carrito.recetasPendientes().length === 0,
  );

  protected readonly itemsVenta = computed(() =>
    this.carrito.lineas().map((l) => ({
      productoId: l.producto.id,
      cantidad: l.cantidad,
      descuentoPct: l.descuentoPct || 0,
      numeroReceta: l.numeroReceta || null,
    })),
  );

  // ---------- Acciones ----------
  agregar(p: ProductoResumen): void {
    const err = this.carrito.agregar(p);
    if (err) {
      this.mostrarAviso('error', err);
      return;
    }
    if (p.requiereReceta) this.mostrarAviso('ok', `${p.nombreComercial}: capture el número de receta.`);
    this.q.set('');
    this.resultadoSel.set(0);
    this.enfocarBuscador();
  }

  /** Enter en el buscador: código exacto (lector) o el resultado resaltado. */
  confirmarBusqueda(): void {
    const texto = this.q().trim();
    if (!texto) return;
    if (ES_CODIGO.test(texto)) {
      this.catalogo.porCodigo(texto).subscribe({
        next: (p) => this.agregar(p),
        error: (e) => {
          const r = this.resultados()[this.resultadoSel()];
          if (r) this.agregar(r);
          else this.mostrarAviso('error', mensajeError(e, 'Código no encontrado.'));
        },
      });
      return;
    }
    const r = this.resultados()[this.resultadoSel()];
    if (r) this.agregar(r);
  }

  cambiarCantidad(i: number, valor: number): void {
    const err = this.carrito.cambiarCantidad(i, Math.floor(Number(valor) || 0));
    if (err) this.mostrarAviso('error', err);
  }

  fijarDescuento(i: number, valor: number): void {
    const max = this.descuentoMax();
    const pct = Math.min(Math.max(0, Math.round((Number(valor) || 0) * 100) / 100), max);
    if ((Number(valor) || 0) > max) this.mostrarAviso('error', `El descuento máximo permitido es ${max} %.`);
    this.carrito.actualizar(i, { descuentoPct: pct });
  }

  abrirCobro(): void {
    if (!this.turnoAbierto()) return;
    if (this.carrito.vacio()) return;
    const pendientes = this.carrito.recetasPendientes();
    if (pendientes.length) {
      this.mostrarAviso('error', `Falta número de receta: ${pendientes.map((l) => l.producto.nombreComercial).join(', ')}`);
      return;
    }
    this.cobrando.set(true);
  }

  ventaCompletada(v: Venta): void {
    this.cobrando.set(false);
    this.carrito.vaciar();
    this.ultimaVenta.set(v);
  }

  cerrarTicket(): void {
    this.ultimaVenta.set(null);
    this.enfocarBuscador();
  }

  imprimir(): void {
    window.print();
  }

  vaciar(): void {
    if (!this.carrito.vacio() && confirm('¿Vaciar el carrito actual?')) {
      this.carrito.vaciar();
      this.enfocarBuscador();
    }
  }

  turnoAbiertoOk(): void {
    this.recargaTurno.update((n) => n + 1);
  }

  // ---------- Teclado ----------
  @HostListener('document:keydown', ['$event'])
  atajos(ev: KeyboardEvent): void {
    if (this.cobrando()) return;
    if (this.ultimaVenta()) {
      if (ev.key === 'Escape' || ev.key === 'Enter') {
        ev.preventDefault();
        this.cerrarTicket();
      }
      return;
    }
    if (!this.turnoAbierto()) return;

    const destino = ev.target as HTMLElement;
    const enBuscador = destino === this.buscador()?.nativeElement;
    const enOtroInput = !enBuscador && ['INPUT', 'SELECT', 'TEXTAREA'].includes(destino?.tagName);

    switch (ev.key) {
      case 'F2':
        ev.preventDefault();
        this.enfocarBuscador();
        return;
      case 'F4':
        ev.preventDefault();
        this.abrirCobro();
        return;
      case 'F8':
        ev.preventDefault();
        this.vaciar();
        return;
    }
    if (enOtroInput) return;

    const hayResultados = this.resultados().length > 0;
    if (ev.key === 'ArrowDown' && hayResultados) {
      ev.preventDefault();
      this.resultadoSel.update((i) => Math.min(i + 1, this.resultados().length - 1));
    } else if (ev.key === 'ArrowUp' && hayResultados) {
      ev.preventDefault();
      this.resultadoSel.update((i) => Math.max(i - 1, 0));
    } else if (ev.key === 'Escape') {
      this.q.set('');
    } else if (!this.q() && (ev.key === '+' || ev.key === '-')) {
      // Con el buscador vacío, +/- ajustan la línea seleccionada del carrito.
      ev.preventDefault();
      const i = this.carrito.seleccion();
      const l = this.carrito.lineas()[i];
      if (l) this.cambiarCantidad(i, l.cantidad + (ev.key === '+' ? 1 : -1));
    } else if (!this.q() && ev.key === 'Delete') {
      ev.preventDefault();
      if (this.carrito.lineas().length) this.carrito.quitar(this.carrito.seleccion());
    } else if (!this.q() && (ev.key === 'ArrowDown' || ev.key === 'ArrowUp')) {
      ev.preventDefault();
      const n = this.carrito.lineas().length;
      this.carrito.seleccion.update((i) => Math.max(0, Math.min(n - 1, i + (ev.key === 'ArrowDown' ? 1 : -1))));
    }
  }

  private enfocarBuscador(): void {
    queueMicrotask(() => this.buscador()?.nativeElement.focus());
  }

  private mostrarAviso(tipo: 'error' | 'ok', texto: string): void {
    this.aviso.set({ tipo, texto });
    clearTimeout(this.avisoTimer);
    this.avisoTimer = setTimeout(() => this.aviso.set(null), 4000);
  }
}
