import { ChangeDetectionStrategy, Component, inject, output, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { catchError, of } from 'rxjs';
import { mensajeError } from '../../core/models/api.models';
import { Turno } from '../../core/models/caja.models';
import { CajaService } from '../../core/services/caja.service';
import { SucursalContextService } from '../../core/services/sucursal-context.service';
import { Icon } from '../../shared/ui/icon';

/** Apertura de turno: requisito para vender. */
@Component({
  selector: 'app-apertura-turno',
  imports: [FormsModule, Icon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <section class="card apertura">
      <div class="icono"><app-icon name="lock-open" [size]="26" /></div>
      <h2>Abrir turno de caja</h2>
      <p class="muted">Para vender en <strong>{{ ctx.activa()?.nombre }}</strong> registre la caja y el efectivo inicial.</p>
      @if (error(); as e) { <div class="alert alert-danger">{{ e }}</div> }
      <form (ngSubmit)="abrir()" class="form">
        <div class="field">
          <label for="caja">Caja</label>
          <select id="caja" class="select input-lg" [(ngModel)]="cajaId" name="caja" required>
            @for (c of cajas(); track c.id) {
              <option [ngValue]="c.id" [disabled]="!!c.turnoId">
                {{ c.nombre }}{{ c.turnoId ? ' — en uso por ' + c.cajero : '' }}
              </option>
            }
          </select>
        </div>
        <div class="field">
          <label for="monto">Efectivo inicial (fondo)</label>
          <input id="monto" class="input input-lg num" type="number" min="0" step="0.01" [(ngModel)]="monto" name="monto" required />
        </div>
        <button class="btn btn-primary btn-lg" type="submit" [disabled]="enviando() || !cajaId">
          {{ enviando() ? 'Abriendo…' : 'Abrir turno' }}
        </button>
      </form>
    </section>
  `,
  styles: `
    .apertura { max-width: 440px; margin: var(--sp-8) auto; padding: var(--sp-8); display: flex; flex-direction: column; gap: var(--sp-3); text-align: center; align-items: center; }
    .icono { display: grid; place-items: center; width: 56px; height: 56px; border-radius: 50%; background: var(--primary-soft); color: var(--primary); }
    .form { display: flex; flex-direction: column; gap: var(--sp-4); width: 100%; text-align: left; margin-top: var(--sp-3); }
  `,
})
export class AperturaTurno {
  private readonly cajaService = inject(CajaService);
  protected readonly ctx = inject(SucursalContextService);
  readonly abierto = output<Turno>();

  protected readonly cajas = toSignal(this.cajaService.cajas().pipe(catchError(() => of([]))), { initialValue: [] });
  protected cajaId: number | null = null;
  protected monto = 50;
  protected readonly enviando = signal(false);
  protected readonly error = signal<string | null>(null);

  abrir(): void {
    if (!this.cajaId) return;
    this.enviando.set(true);
    this.error.set(null);
    this.cajaService.abrirTurno(this.cajaId, Number(this.monto) || 0).subscribe({
      next: (t) => this.abierto.emit(t),
      error: (e) => {
        this.enviando.set(false);
        this.error.set(mensajeError(e, 'No se pudo abrir el turno.'));
      },
    });
  }
}
