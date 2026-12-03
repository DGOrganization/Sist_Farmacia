import { DOCUMENT } from '@angular/common';
import { Injectable, effect, inject, signal } from '@angular/core';

export type Tema = 'light' | 'dark';
const CLAVE = 'farmacia.tema';

/**
 * Tema claro/oscuro. Aplica data-theme en <html> y persiste la preferencia.
 * Si el usuario nunca eligió, sigue la preferencia del sistema operativo.
 */
@Injectable({ providedIn: 'root' })
export class ThemeService {
  private readonly doc = inject(DOCUMENT);
  readonly tema = signal<Tema>(this.inicial());

  constructor() {
    effect(() => {
      const t = this.tema();
      this.doc.documentElement.setAttribute('data-theme', t);
      try {
        localStorage.setItem(CLAVE, t);
      } catch {
        /* almacenamiento no disponible: se mantiene solo en memoria */
      }
    });
  }

  alternar(): void {
    this.tema.update((t) => (t === 'dark' ? 'light' : 'dark'));
  }

  private inicial(): Tema {
    try {
      const guardado = localStorage.getItem(CLAVE);
      if (guardado === 'light' || guardado === 'dark') return guardado;
    } catch {
      /* ignorar */
    }
    return this.doc.defaultView?.matchMedia?.('(prefers-color-scheme: dark)').matches ? 'dark' : 'light';
  }
}
