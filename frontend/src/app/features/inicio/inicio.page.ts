import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ETIQUETA_ROL } from '../../core/models/auth.models';
import { AuthService } from '../../core/services/auth.service';
import { SucursalContextService } from '../../core/services/sucursal-context.service';
import { NAV_ITEMS } from '../../layout/nav';
import { Icon } from '../../shared/ui/icon';

@Component({
  selector: 'app-inicio-page',
  imports: [RouterLink, Icon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="page">
      <header class="page-header">
        <div>
          <h1>Hola, {{ primerNombre() }}</h1>
          <p class="subtitle">{{ etiquetaRol[auth.rol()!] }} · operando en <strong>{{ ctx.activa()?.nombre }}</strong></p>
        </div>
      </header>

      <section class="accesos">
        @for (item of accesos(); track item.ruta) {
          <a class="card acceso" [routerLink]="item.ruta">
            <span class="icono"><app-icon [name]="item.icono" [size]="22" /></span>
            <strong>{{ item.etiqueta }}</strong>
            @if (item.atajo) {
              <kbd>{{ item.atajo }}</kbd>
            }
            <app-icon name="chevron-right" class="flecha" />
          </a>
        } @empty {
          <div class="card card-body muted">Los módulos operativos aparecerán aquí.</div>
        }
      </section>

      <section class="card card-body contexto">
        <app-icon name="info" />
        <p class="text-sm">
          Toda operación (ventas, inventario, caja) se registra en la <strong>sucursal activa</strong> que aparece en
          la barra superior. El servidor valida que usted tenga acceso a esa sucursal.
        </p>
      </section>
    </div>
  `,
  styles: `
    .accesos { display: grid; grid-template-columns: repeat(auto-fill, minmax(240px, 1fr)); gap: var(--sp-4); }
    .acceso {
      display: flex; align-items: center; gap: var(--sp-3); padding: var(--sp-4) var(--sp-5);
      color: var(--text); text-decoration: none; transition: border-color var(--transition), box-shadow var(--transition);
      strong { flex: 1; }
      &:hover { border-color: var(--primary); box-shadow: var(--shadow-md); text-decoration: none; }
    }
    .icono { display: grid; place-items: center; width: 42px; height: 42px; border-radius: var(--radius-md);
      background: var(--primary-soft); color: var(--primary); }
    .flecha { color: var(--text-muted); }
    .contexto { display: flex; gap: var(--sp-3); align-items: flex-start; color: var(--text-muted); }
  `,
})
export class InicioPage {
  protected readonly auth = inject(AuthService);
  protected readonly ctx = inject(SucursalContextService);
  protected readonly etiquetaRol = ETIQUETA_ROL;

  protected readonly primerNombre = computed(() => this.auth.usuario()?.nombreCompleto.split(' ')[0] ?? '');
  protected readonly accesos = computed(() => {
    const rol = this.auth.rol();
    return NAV_ITEMS.filter((i) => i.ruta !== '/inicio' && rol && i.roles.includes(rol));
  });
}
