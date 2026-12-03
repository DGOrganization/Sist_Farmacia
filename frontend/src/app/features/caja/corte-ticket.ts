import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { DatePipe } from '@angular/common';
import { ResumenTurno } from '../../core/models/caja.models';
import { MonedaPipe } from '../../shared/pipes/moneda.pipe';

/** Corte de caja imprimible: X (parcial) si el turno está abierto, Z si está cerrado. */
@Component({
  selector: 'app-corte-ticket',
  imports: [DatePipe, MonedaPipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @let r = resumen();
    @let t = r.turno;
    <article class="ticket">
      <header>
        <strong>CORTE {{ t.estado === 'CERRADO' ? 'Z (cierre)' : 'X (parcial)' }}</strong>
        <span>{{ t.caja }} · {{ t.cajero }}</span>
        <span>Apertura {{ t.abiertoEn | date: 'dd/MM/yyyy HH:mm' }}</span>
        @if (t.cerradoEn) { <span>Cierre {{ t.cerradoEn | date: 'dd/MM/yyyy HH:mm' }}</span> }
        <span>Impreso {{ ahora | date: 'dd/MM/yyyy HH:mm' }}</span>
      </header>
      <dl>
        <div><dt>Ventas completadas</dt><dd>{{ r.ventas }}</dd></div>
        <div><dt>Total vendido</dt><dd>{{ r.totalVendido | moneda }}</dd></div>
        <div><dt>Ventas anuladas</dt><dd>{{ r.ventasAnuladas }} ({{ r.totalAnulado | moneda }})</dd></div>
      </dl>
      <dl>
        <div><dt>Efectivo</dt><dd>{{ r.ventasEfectivo | moneda }}</dd></div>
        <div><dt>Tarjeta</dt><dd>{{ r.ventasTarjeta | moneda }}</dd></div>
        <div><dt>Transferencia</dt><dd>{{ r.ventasTransferencia | moneda }}</dd></div>
      </dl>
      <dl>
        <div><dt>Fondo inicial</dt><dd>{{ t.montoApertura | moneda }}</dd></div>
        <div><dt>+ Ventas en efectivo</dt><dd>{{ r.ventasEfectivo | moneda }}</dd></div>
        <div><dt>+ Ingresos</dt><dd>{{ r.ingresos | moneda }}</dd></div>
        <div><dt>− Egresos</dt><dd>{{ r.egresos | moneda }}</dd></div>
        <div class="total"><dt>EFECTIVO ESPERADO</dt><dd>{{ r.efectivoEsperado | moneda }}</dd></div>
        @if (t.estado === 'CERRADO') {
          <div><dt>Efectivo contado</dt><dd>{{ t.efectivoDeclarado | moneda }}</dd></div>
          <div class="total"><dt>DIFERENCIA</dt><dd>{{ t.diferencia | moneda }}</dd></div>
          @if (t.observaciones) { <p class="obs">Obs.: {{ t.observaciones }}</p> }
        }
      </dl>
      <footer>Firma cajero ____________ &nbsp; Supervisor ____________</footer>
    </article>
  `,
  styles: `
    .ticket { max-width: 340px; margin: 0 auto; padding: var(--sp-4); background: #fff; color: #111; border-radius: var(--radius-md);
      font: 12px/1.5 ui-monospace, Menlo, Consolas, monospace; font-variant-numeric: tabular-nums; }
    header { display: flex; flex-direction: column; align-items: center; gap: 1px; padding-bottom: 8px; border-bottom: 1px dashed #999; }
    header strong { font-size: 14px; }
    dl { margin: 0; padding: 8px 0; border-bottom: 1px dashed #999; }
    dl div { display: flex; justify-content: space-between; }
    dt, dd { margin: 0; }
    .total { font-weight: 700; }
    .obs { margin: 4px 0 0; }
    footer { padding-top: 16px; text-align: center; }
  `,
})
export class CorteTicket {
  readonly resumen = input.required<ResumenTurno>();
  protected readonly ahora = new Date();
}
