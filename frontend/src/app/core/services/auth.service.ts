import { HttpClient } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { Observable, tap } from 'rxjs';
import { environment } from '../../../environments/environment';
import { LoginRequest, LoginResponse, PerfilUsuario, Rol } from '../models/auth.models';

const CLAVE_SESION = 'farmacia.sesion';

interface Sesion {
  token: string;
  expiraEn: string;
  usuario: PerfilUsuario;
}

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);

  private readonly sesion = signal<Sesion | null>(this.restaurar());

  readonly usuario = computed(() => this.sesion()?.usuario ?? null);
  readonly autenticado = computed(() => this.sesion() !== null);
  readonly rol = computed<Rol | null>(() => this.usuario()?.rol ?? null);

  get token(): string | null {
    const s = this.sesion();
    if (!s) return null;
    if (new Date(s.expiraEn).getTime() <= Date.now()) {
      this.limpiar();
      return null;
    }
    return s.token;
  }

  login(datos: LoginRequest): Observable<LoginResponse> {
    return this.http.post<LoginResponse>(`${environment.apiUrl}/auth/login`, datos).pipe(
      tap((r) => this.guardar({ token: r.token, expiraEn: r.expiraEn, usuario: r.usuario })),
    );
  }

  /** Refresca perfil (sucursales asignadas pueden cambiar). */
  refrescarPerfil(): Observable<PerfilUsuario> {
    return this.http.get<PerfilUsuario>(`${environment.apiUrl}/auth/me`).pipe(
      tap((usuario) => {
        const s = this.sesion();
        if (s) this.guardar({ ...s, usuario });
      }),
    );
  }

  tieneRol(...roles: Rol[]): boolean {
    const r = this.rol();
    return r !== null && roles.includes(r);
  }

  logout(): void {
    this.limpiar();
    this.router.navigate(['/login']);
  }

  private guardar(s: Sesion): void {
    this.sesion.set(s);
    try {
      localStorage.setItem(CLAVE_SESION, JSON.stringify(s));
    } catch {
      /* ignorar */
    }
  }

  private limpiar(): void {
    this.sesion.set(null);
    try {
      localStorage.removeItem(CLAVE_SESION);
    } catch {
      /* ignorar */
    }
  }

  private restaurar(): Sesion | null {
    try {
      const raw = localStorage.getItem(CLAVE_SESION);
      if (!raw) return null;
      const s = JSON.parse(raw) as Sesion;
      return new Date(s.expiraEn).getTime() > Date.now() ? s : null;
    } catch {
      return null;
    }
  }
}
