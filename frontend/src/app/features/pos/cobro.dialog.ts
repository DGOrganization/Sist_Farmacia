import { ChangeDetectionStrategy, Component, ElementRef, afterNextRender, computed, inject, input, output, signal, viewChild } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { mensajeError } from '../../core/models/api.models';
import { PagoVenta, RegistrarVentaRequest, TipoDocumento, Venta } from '../../core/models/venta.models';
import { VentaService } from '../../core/services/venta.service';
import { MonedaPipe } from '../../shared/pipes/moneda.pipe';
import { Icon } from '../../shared/ui/icon';
import { aCentavos } from './montos';

/**
 * Cobro con pagos mixtos (efectivo + tarjeta + transferencia). La clave de idempotencia se genera
 * al abrir el diálogo y se reutiliza en reintentos: si la red falla tras registrar, no se duplica la venta.
 */
@Component({
  selector: 'app-cobro-dialog',
  imports: [FormsModule, MonedaPipe, Icon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './cobro.dialog.html',
  styleUrl: './cobro.dialog.scss',
})
export class CobroDialog {
  private readonly ventas = inject(VentaService);

  readonly total = input.required<number>();
  readonly items = input.required<RegistrarVentaRequest['items']>();
  readonly cerrar = output<void>();
  readonly completado = output<Venta>();

  private readonly efectivoInput = viewChild<ElementRef<HTMLInputElement>>('efectivoInput');

  private readonly clave = crypto.randomUUID();
  protected tipoDocumento: TipoDocumento = 'TICKET';
  protected clienteNombre = '';
  protected clienteDocumento = '';
  protected readonly efectivo = signal<number | null>(null);
  protected readonly tarjeta = signal<number | null>(null);
  protected readonly transferencia = signal<number | null>(null);
  protected refTarjeta = '';
  protected refTransferencia = '';

  protected readonly enviando = signal(false);
  protected readonly error = signal<string | null>(null);

  protected readonly calculo = computed(() => {
    const total = aCentavos(this.total());
    const noEfectivo = aCentavos(this.tarjeta() ?? 0) + aCentavos(this.transferencia() ?? 0);
    const efectivo = aCentavos(this.efectivo() ?? 0);
    const porCubrirEfectivo = Math.max(0, total - noEfectivo);
    const pagado = noEfectivo + efectivo;
    return {
      excedeNoEfectivo: noEfectivo > total,
      restante: Math.max(0, total - pagado) / 100,
      cambio: Math.max(0, efectivo - porCubrirEfectivo) / 100,
      completo: pagado >= total && noEfectivo <= total,
    };
  });

  protected readonly sugerencias = computed(() => {
    const t = this.total();
    const set = new Set<number>([Math.round(t * 100) / 100]);
    for (const b of [1, 5, 10, 20, 50, 100]) {
      const v = Math.ceil(t / b) * b;
      if (v >= t) set.add(v);
    }
    return [...set].sort((a, b) => a - b).slice(0, 5);
  });

  constructor() {
    afterNextRender(() => this.efectivoInput()?.nativeElement.focus());
  }

  completarCon(metodo: 'EFECTIVO' | 'TARJETA' | 'TRANSFERENCIA'): void {
    const otros =
      (metodo !== 'TARJETA' ? aCentavos(this.tarjeta() ?? 0) : 0) +
      (metodo !== 'TRANSFERENCIA' ? aCentavos(this.transferencia() ?? 0) : 0) +
      (metodo !== 'EFECTIVO' ? aCentavos(this.efectivo() ?? 0) : 0);
    const resto = Math.max(0, aCentavos(this.total()) - otros) / 100;
    if (metodo === 'EFECTIVO') this.efectivo.set(resto);
    if (metodo === 'TARJETA') this.tarjeta.set(resto);
    if (metodo === 'TRANSFERENCIA') this.transferencia.set(resto);
  }

  confirmar(): void {
    const c = this.calculo();
    if (!c.completo || this.enviando()) {
      this.error.set(c.excedeNoEfectivo ? 'Tarjeta/transferencia no pueden superar el total.' : 'El pago no cubre el total.');
      return;
    }
    if (this.tipoDocumento === 'CREDITO_FISCAL' && (!this.clienteNombre.trim() || !this.clienteDocumento.trim())) {
      this.error.set('El crédito fiscal requiere nombre y NRC/NIT del cliente.');
      return;
    }
    const pagos: PagoVenta[] = [];
    if (this.tarjeta()) pagos.push({ metodo: 'TARJETA', monto: this.tarjeta()!, referencia: this.refTarjeta || null });
    if (this.transferencia())
      pagos.push({ metodo: 'TRANSFERENCIA', monto: this.transferencia()!, referencia: this.refTransferencia || null });
    if (this.efectivo() && aCentavos(this.efectivo()!) > 0 && aCentavos(this.total()) > aCentavos((this.tarjeta() ?? 0) + (this.transferencia() ?? 0)))
      pagos.push({ metodo: 'EFECTIVO', monto: this.efectivo()! });

    this.enviando.set(true);
    this.error.set(null);
    this.ventas
      .registrar({
        claveIdempotencia: this.clave,
        tipoDocumento: this.tipoDocumento,
        clienteNombre: this.clienteNombre || null,
        clienteDocumento: this.clienteDocumento || null,
        items: this.items(),
        pagos,
      })
      .subscribe({
        next: (v) => this.completado.emit(v),
        error: (e) => {
          this.enviando.set(false);
          this.error.set(mensajeError(e, 'No se pudo registrar la venta. Puede reintentar sin riesgo de duplicarla.'));
        },
      });
  }
}
