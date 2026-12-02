import { Injectable, computed, effect, inject, signal } from '@angular/core';
import { Sucursal } from '../models/auth.models';
import { AuthService } from './auth.service';

const CLAVE = 'farmacia.sucursalActiva';

/**
 * Sucursal activa en la que opera el usuario. Se envía en cada petición
 * (cabecera X-Sucursal-Id); el backend valida que el usuario tenga acceso.
 */
@Injectable({ providedIn: 'root' })
export class SucursalContextService {
  private readonly auth = inject(AuthService);
  private readonly seleccionId = signal<number | null>(this.leer());

  readonly disponibles = computed<Sucursal[]>(() => this.auth.usuario()?.sucursales ?? []);

  /** Sucursal activa: la elegida si sigue permitida; si no, la primera asignada. */
  readonly activa = computed<Sucursal | null>(() => {
    const lista = this.disponibles();
    if (lista.length === 0) return null;
    return lista.find((s) => s.id === this.seleccionId()) ?? lista[0];
  });

  readonly puedeCambiar = computed(() => this.disponibles().length > 1);

  constructor() {
    effect(() => {
      const id = this.activa()?.id;
      try {
        if (id) localStorage.setItem(CLAVE, String(id));
      } catch {
        /* ignorar */
      }
    });
  }

  seleccionar(id: number): void {
    if (this.disponibles().some((s) => s.id === id)) {
      this.seleccionId.set(id);
    }
  }

  private leer(): number | null {
    try {
      const v = localStorage.getItem(CLAVE);
      return v ? Number(v) : null;
    } catch {
      return null;
    }
  }
}
