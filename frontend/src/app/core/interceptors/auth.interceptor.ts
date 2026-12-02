import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { catchError, throwError } from 'rxjs';
import { environment } from '../../../environments/environment';
import { AuthService } from '../services/auth.service';
import { SucursalContextService } from '../services/sucursal-context.service';

/** Adjunta el token y la sucursal activa a toda llamada a la API; cierra sesión ante 401. */
export const authInterceptor: HttpInterceptorFn = (req, next) => {
  if (!req.url.startsWith(environment.apiUrl)) return next(req);

  const auth = inject(AuthService);
  const sucursales = inject(SucursalContextService);

  const headers: Record<string, string> = {};
  const token = auth.token;
  if (token) headers['Authorization'] = `Bearer ${token}`;
  const sucursal = sucursales.activa();
  if (sucursal && !req.headers.has('X-Sucursal-Id')) headers['X-Sucursal-Id'] = String(sucursal.id);

  return next(req.clone({ setHeaders: headers })).pipe(
    catchError((err: HttpErrorResponse) => {
      if (err.status === 401 && !req.url.endsWith('/auth/login')) auth.logout();
      return throwError(() => err);
    }),
  );
};
