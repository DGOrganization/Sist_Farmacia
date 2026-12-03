import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { ETIQUETA_ROL } from '../core/models/auth.models';
import { AuthService } from '../core/services/auth.service';
import { Icon } from '../shared/ui/icon';
import { SucursalSelector } from '../shared/ui/sucursal-selector';
import { ThemeToggle } from '../shared/ui/theme-toggle';
import { NAV_ITEMS } from './nav';

@Component({
  selector: 'app-shell',
  imports: [RouterOutlet, RouterLink, RouterLinkActive, Icon, ThemeToggle, SucursalSelector],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './shell.html',
  styleUrl: './shell.scss',
})
export class Shell {
  protected readonly auth = inject(AuthService);
  protected readonly menuAbierto = signal(false);
  protected readonly etiquetaRol = ETIQUETA_ROL;

  protected readonly items = computed(() => {
    const rol = this.auth.rol();
    return NAV_ITEMS.filter((i) => rol && i.roles.includes(rol));
  });

  protected readonly iniciales = computed(() =>
    (this.auth.usuario()?.nombreCompleto ?? '?')
      .split(' ')
      .slice(0, 2)
      .map((p) => p[0])
      .join('')
      .toUpperCase(),
  );
}
