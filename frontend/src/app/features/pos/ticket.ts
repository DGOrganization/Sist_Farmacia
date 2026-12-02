import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { DatePipe } from '@angular/common';
import { ETIQUETA_DOCUMENTO, ETIQUETA_METODO, Venta } from '../../core/models/venta.models';
import { MonedaPipe } from '../../shared/pipes/moneda.pipe';

/** Comprobante imprimible (80 mm). Al imprimir solo se muestra este bloque (ver estilos de impresión). */
@Component({
  selector: 'app-ticket',
  imports: [MonedaPipe, DatePipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @let v = venta();
    <article class="ticket" [class.anulada]="v.estado === 'ANULADA'">
      <header>
        <strong>FARMACIA POS</strong>
        <span>{{ v.sucursal }}</span>
        <span>{{ etiquetaDoc[v.tipoDocumento] }} N.º {{ v.numero }}</span>
        <span>{{ v.creadoEn | date: 'dd/MM/yyyy HH:mm' }} · {{ v.caja }}</span>
        <span>Atendió: {{ v.cajero }}</span>
        @if (v.clienteNombre) { <span>Cliente: {{ v.clienteNombre }} {{ v.clienteDocumento ? '(' + v.clienteDocumento + ')' : '' }}</span> }
      </header>
      @if (v.estado === 'ANULADA') {
        <p class="sello">ANULADA — {{ v.motivoAnulacion }}</p>
      }
      <table>
        @for (l of v.lineas; track l.productoId) {
          <tr><td colspan="2" class="prod">{{ l.nombreComercial }} <small>{{ l.presentacion }}</small></td></tr>
          <tr>
            <td class="det">{{ l.cantidad }} × {{ l.precioUnitario | moneda }}
              @if (l.descuento > 0) { <small>desc. {{ l.descuento | moneda }}</small> }
              @if (l.numeroReceta) { <small>Rx {{ l.numeroReceta }}</small> }
              <small class="lotes">Lote:
                @for (lt of l.lotes; track lt.numeroLote) {
                  <span>{{ lt.numeroLote }} ({{ lt.cantidad }}) </span>
                }
              </small>
            </td>
            <td class="num">{{ l.total | moneda }}</td>
          </tr>
        }
      </table>
      <dl>
        <div><dt>Subtotal (sin IVA)</dt><dd class="num">{{ v.subtotal | moneda }}</dd></div>
        <div><dt>IVA</dt><dd class="num">{{ v.impuesto | moneda }}</dd></div>
        @if (v.descuento > 0) { <div><dt>Descuentos</dt><dd class="num">−{{ v.descuento | moneda }}</dd></div> }
        <div class="total"><dt>TOTAL</dt><dd class="num">{{ v.total | moneda }}</dd></div>
        @for (p of v.pagos; track $index) {
          <div><dt>{{ etiquetaMetodo[p.metodo] }}{{ p.referencia ? ' · ' + p.referencia : '' }}</dt>
            <dd class="num">{{ (p.montoRecibido ?? p.monto) | moneda }}</dd></div>
        }
        @if (v.cambio > 0) { <div class="total"><dt>CAMBIO</dt><dd class="num">{{ v.cambio | moneda }}</dd></div> }
      </dl>
      @if (v.devoluciones.length) {
        <section class="devs">
          <strong>DEVOLUCIONES</strong>
          @for (d of v.devoluciones; track d.id) {
            <div class="dev">
              <div class="fila"><span>{{ d.numero }} · {{ d.creadoEn | date: 'dd/MM/yyyy HH:mm' }}</span><span class="num">−{{ d.total | moneda }}</span></div>
              @for (l of d.lineas; track l.productoId + '-' + l.reintegrado) {
                <small>{{ l.cantidad }} × {{ l.nombreComercial }} {{ l.reintegrado ? '(reintegrado)' : '(merma)' }}</small>
              }
              <small>{{ etiquetaMetodo[d.metodoReembolso] }}{{ d.referencia ? ' · ' + d.referencia : '' }} · {{ d.motivo }}</small>
            </div>
          }
          <div class="fila total"><span>NETO</span><span class="num">{{ v.total - v.totalDevuelto | moneda }}</span></div>
        </section>
      }
      <footer>Gracias por su compra. Conserve este comprobante.</footer>
    </article>
  `,
  styles: `
    .ticket {
      width: 100%; max-width: 340px; margin: 0 auto; padding: var(--sp-4);
      background: #fff; color: #111; border-radius: var(--radius-md);
      font: 12px/1.45 ui-monospace, 'SFMono-Regular', Menlo, Consolas, monospace;
      font-variant-numeric: tabular-nums;
    }
    header { display: flex; flex-direction: column; align-items: center; text-align: center; gap: 1px;
      padding-bottom: 8px; border-bottom: 1px dashed #999; }
    header strong { font-size: 14px; }
    table { width: 100%; border-collapse: collapse; margin: 8px 0; }
    td { vertical-align: top; padding: 1px 0; }
    .prod { font-weight: 700; padding-top: 6px; }
    .det small { display: block; color: #444; }
    .num { text-align: right; white-space: nowrap; }
    dl { margin: 0; padding-top: 8px; border-top: 1px dashed #999; }
    dl div { display: flex; justify-content: space-between; }
    dt, dd { margin: 0; }
    .total { font-weight: 700; font-size: 14px; margin-top: 4px; }
    footer { text-align: center; margin-top: 10px; padding-top: 8px; border-top: 1px dashed #999; }
    .devs { margin-top: 8px; padding-top: 8px; border-top: 1px dashed #999; display: flex; flex-direction: column; gap: 4px; }
    .dev small { display: block; color: #444; }
    .fila { display: flex; justify-content: space-between; }
    .sello { text-align: center; font-weight: 700; color: #b42318; border: 2px solid #b42318; padding: 4px; margin: 8px 0; }
  `,
})
export class Ticket {
  readonly venta = input.required<Venta>();
  protected readonly etiquetaDoc = ETIQUETA_DOCUMENTO;
  protected readonly etiquetaMetodo = ETIQUETA_METODO;
}
