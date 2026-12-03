import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { ThemeService } from '../../core/services/theme.service';
import { Icon } from './icon';

@Component({
  selector: 'app-theme-toggle',
  imports: [Icon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <button type="button" class="btn btn-ghost btn-icon" (click)="theme.alternar()"
            [attr.aria-label]="etiqueta()" [title]="etiqueta()">
      <app-icon [name]="theme.tema() === 'dark' ? 'sun' : 'moon'" />
    </button>
  `,
})
export class ThemeToggle {
  protected readonly theme = inject(ThemeService);
  protected readonly etiqueta = computed(() =>
    this.theme.tema() === 'dark' ? 'Cambiar a tema claro' : 'Cambiar a tema oscuro',
  );
}
