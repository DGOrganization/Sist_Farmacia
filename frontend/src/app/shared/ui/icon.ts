import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { LucideAngularModule } from 'lucide-angular';

/**
 * Icono uniforme (Lucide, trazo 1.75). Todos los iconos del sistema pasan por aquí
 * para mantener tamaño y grosor consistentes. Los iconos disponibles se registran
 * en app.config.ts (APP_ICONS).
 */
@Component({
  selector: 'app-icon',
  imports: [LucideAngularModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<lucide-icon [name]="name()" [size]="size()" [strokeWidth]="1.75" aria-hidden="true" />`,
  styles: `:host { display: inline-flex; flex-shrink: 0; line-height: 0; }`,
})
export class Icon {
  readonly name = input.required<string>();
  readonly size = input<number>(18);
}
