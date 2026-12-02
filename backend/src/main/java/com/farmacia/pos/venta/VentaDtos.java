package com.farmacia.pos.venta;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class VentaDtos {

    private VentaDtos() {
    }

    public enum TipoDocumento { TICKET, FACTURA, CREDITO_FISCAL }

    public enum MetodoPago { EFECTIVO, TARJETA, TRANSFERENCIA }

    public record ItemVenta(
            @NotNull Long productoId,
            @NotNull @Min(1) @Max(9999) Integer cantidad,
            @DecimalMin("0.00") @DecimalMax("100.00") @Digits(integer = 3, fraction = 2) BigDecimal descuentoPct,
            @Size(max = 40) String numeroReceta) {
    }

    /**
     * Pago. Para EFECTIVO, {@code monto} es el efectivo ENTREGADO por el cliente; el sistema calcula
     * el monto aplicado y el cambio. Para TARJETA/TRANSFERENCIA, {@code monto} es lo cobrado (sin cambio).
     */
    public record PagoVenta(
            @NotNull MetodoPago metodo,
            @NotNull @DecimalMin(value = "0.01") @Digits(integer = 10, fraction = 2) BigDecimal monto,
            @Size(max = 60) String referencia) {
    }

    public record RegistrarVentaRequest(
            @NotNull UUID claveIdempotencia,
            TipoDocumento tipoDocumento,
            @Size(max = 150) String clienteNombre,
            @Size(max = 30) String clienteDocumento,
            @NotEmpty @Size(max = 60) List<@Valid ItemVenta> items,
            @NotEmpty @Size(max = 4) List<@Valid PagoVenta> pagos) {
    }

    public record AnularVentaRequest(@NotBlank @Size(min = 5, max = 250) String motivo) {
    }

    // ---------- Respuestas ----------
    public record LoteVendido(String numeroLote, java.time.LocalDate fechaVencimiento, int cantidad) {
    }

    public record LineaVenta(long productoId, String sku, String nombreComercial, String presentacion,
                             int cantidad, BigDecimal precioUnitario, BigDecimal descuento, BigDecimal impuesto,
                             BigDecimal total, String numeroReceta, List<LoteVendido> lotes, int cantidadDevuelta) {
    }

    public record PagoRegistrado(MetodoPago metodo, BigDecimal monto, BigDecimal montoRecibido, BigDecimal cambio,
                                 String referencia) {
    }

    public record Venta(long id, String numero, TipoDocumento tipoDocumento, String estado, long sucursalId,
                        String sucursal, long turnoId, String caja, String cajero, String clienteNombre,
                        String clienteDocumento, BigDecimal subtotal, BigDecimal impuesto, BigDecimal descuento,
                        BigDecimal total, BigDecimal cambio, OffsetDateTime creadoEn, String motivoAnulacion,
                        OffsetDateTime anuladaEn, List<LineaVenta> lineas, List<PagoRegistrado> pagos,
                        BigDecimal totalDevuelto, List<DevolucionRegistrada> devoluciones) {
    }

    // ---------- Devoluciones ----------
    /** reintegrar=true: el producto está apto y vuelve a su lote; false: merma (no reingresa). */
    public record ItemDevolucion(@NotNull Long productoId, @NotNull @Min(1) @Max(9999) Integer cantidad,
                                 boolean reintegrar) {
    }

    public record DevolucionRequest(
            @NotBlank @Size(min = 5, max = 250) String motivo,
            @NotNull MetodoPago metodoReembolso,
            @Size(max = 60) String referencia,
            @NotEmpty @Size(max = 60) List<@Valid ItemDevolucion> items) {
    }

    public record LineaDevuelta(long productoId, String nombreComercial, int cantidad, BigDecimal total,
                                boolean reintegrado) {
    }

    public record DevolucionRegistrada(long id, String numero, OffsetDateTime creadoEn, String usuario, String motivo,
                                       MetodoPago metodoReembolso, String referencia, BigDecimal total,
                                       BigDecimal impuesto, List<LineaDevuelta> lineas) {
    }

    public record ParametrosVenta(BigDecimal descuentoMaxPct, int diasDevolucion) {
    }

    public record VentaResumen(long id, String numero, TipoDocumento tipoDocumento, String estado, String cajero,
                               String clienteNombre, BigDecimal total, int articulos, String metodos,
                               OffsetDateTime creadoEn, BigDecimal totalDevuelto) {
    }
}
