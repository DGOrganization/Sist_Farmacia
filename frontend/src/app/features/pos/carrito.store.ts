import { Injectable, computed, effect, inject, signal } from '@angular/core';
import { ProductoResumen } from '../../core/models/catalogo.models';
import { SucursalContextService } from '../../core/services/sucursal-context.service';
import { calcularLinea, desdeCentavos } from './montos';

export interface LineaCarrito {
  producto: ProductoResumen;
  cantidad: number;
  descuentoPct: number;
  numeroReceta: string;
}

/**
 * Estado del carrito del POS (Signals). Se guarda en sessionStorage por sucursal para
 * sobrevivir a una recarga accidental sin mezclar carritos entre sucursales.
 */
@Injectable()
export class CarritoStore {
  private readonly ctx = inject(SucursalContextService);
  readonly lineas = signal<LineaCarrito[]>([]);
  readonly seleccion = signal(0);

  readonly calculadas = computed(() =>
    this.lineas().map((l) => ({
      ...l,
      montos: calcularLinea(l.producto.precioVenta, l.cantidad, l.descuentoPct, l.producto.impuestoPct),
    })),
  );

  readonly totales = computed(() => {
    const c = this.calculadas();
    const total = c.reduce((s, l) => s + l.montos.total, 0);
    const impuesto = c.reduce((s, l) => s + l.montos.impuesto, 0);
    const descuento = c.reduce((s, l) => s + l.montos.descuento, 0);
    return {
      articulos: c.reduce((s, l) => s + l.cantidad, 0),
      total: desdeCentavos(total),
      impuesto: desdeCentavos(impuesto),
      descuento: desdeCentavos(descuento),
      subtotal: desdeCentavos(total - impuesto),
      totalCentavos: total,
    };
  });

  /** Líneas con receta obligatoria sin número capturado. */
  readonly recetasPendientes = computed(() =>
    this.lineas().filter((l) => l.producto.requiereReceta && !l.numeroReceta.trim()),
  );

  readonly vacio = computed(() => this.lineas().length === 0);

  private clave = () => `farmacia.carrito.${this.ctx.activa()?.id ?? 0}`;
  private cargado = false;

  constructor() {
    effect(() => {
      // Recarga cuando cambia la sucursal activa.
      const k = this.clave();
      try {
        const raw = sessionStorage.getItem(k);
        this.lineas.set(raw ? (JSON.parse(raw) as LineaCarrito[]) : []);
      } catch {
        this.lineas.set([]);
      }
      this.cargado = true;
    });
    effect(() => {
      const l = this.lineas();
      if (!this.cargado) return;
      try {
        sessionStorage.setItem(this.clave(), JSON.stringify(l));
      } catch {
        /* ignorar */
      }
    });
  }

  /** Agrega 1 unidad (o la cantidad indicada). Devuelve mensaje de error si no hay stock. */
  agregar(p: ProductoResumen, cantidad = 1): string | null {
    const actual = this.lineas();
    const idx = actual.findIndex((l) => l.producto.id === p.id);
    const yaEnCarrito = idx >= 0 ? actual[idx].cantidad : 0;
    if (yaEnCarrito + cantidad > p.stockLocal) {
      return p.stockLocal <= 0
        ? `${p.nombreComercial} está agotado en esta sucursal.`
        : `Solo hay ${p.stockLocal} unidades de ${p.nombreComercial}.`;
    }
    if (idx >= 0) {
      this.lineas.update((ls) => ls.map((l, i) => (i === idx ? { ...l, cantidad: l.cantidad + cantidad, producto: p } : l)));
      this.seleccion.set(idx);
    } else {
      this.lineas.update((ls) => [...ls, { producto: p, cantidad, descuentoPct: 0, numeroReceta: '' }]);
      this.seleccion.set(this.lineas().length - 1);
    }
    return null;
  }

  cambiarCantidad(indice: number, cantidad: number): string | null {
    const l = this.lineas()[indice];
    if (!l) return null;
    if (cantidad <= 0) {
      this.quitar(indice);
      return null;
    }
    if (cantidad > l.producto.stockLocal) {
      return `Solo hay ${l.producto.stockLocal} unidades de ${l.producto.nombreComercial}.`;
    }
    this.actualizar(indice, { cantidad });
    return null;
  }

  actualizar(indice: number, cambios: Partial<LineaCarrito>): void {
    this.lineas.update((ls) => ls.map((l, i) => (i === indice ? { ...l, ...cambios } : l)));
  }

  quitar(indice: number): void {
    this.lineas.update((ls) => ls.filter((_, i) => i !== indice));
    this.seleccion.update((s) => Math.max(0, Math.min(s, this.lineas().length - 1)));
  }

  vaciar(): void {
    this.lineas.set([]);
    this.seleccion.set(0);
  }
}
