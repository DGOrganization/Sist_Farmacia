package com.farmacia.pos.catalogo;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class CatalogoDtos {

    private CatalogoDtos() {
    }

    public enum Alerta { AGOTADO, STOCK_BAJO, POR_VENCER, VENCIDO }

    /** Fila de búsqueda: datos clínicos + stock en la sucursal activa y en el resto de la cadena. */
    public record ProductoResumen(
            long id, String sku, String codigoBarras, String nombreComercial, String principioActivo,
            String concentracion, String formaFarmaceutica, String presentacion, String categoria,
            String laboratorio, BigDecimal precioVenta, BigDecimal impuestoPct, boolean requiereReceta,
            boolean controlado, int stockLocal, int stockMinimo, int stockOtrasSucursales,
            LocalDate proximoVencimiento, List<Alerta> alertas) {
    }

    public record LoteInfo(long id, String numeroLote, LocalDate fechaVencimiento, int cantidad,
                           BigDecimal costoUnitario, long diasParaVencer) {
    }

    public record ExistenciaSucursal(long sucursalId, String codigo, String nombre, int existencia,
                                     boolean esActiva) {
    }

    public record ProductoDetalle(ProductoResumen producto, Long categoriaId, Long laboratorioId,
                                  BigDecimal costoReferencia, String ubicacion, List<LoteInfo> lotes,
                                  List<ExistenciaSucursal> existencias) {
    }

    public record Opcion(long id, String nombre) {
    }

    public record ResumenAlertas(int agotados, int stockBajo, int porVencer, int vencidos, int diasUmbral) {
    }

    public record ProductoRequest(
            @NotBlank @Size(max = 30) @Pattern(regexp = "[A-Za-z0-9-]+", message = "SKU solo admite letras, números y guiones") String sku,
            @Size(max = 30) @Pattern(regexp = "\\d*", message = "El código de barras solo admite dígitos") String codigoBarras,
            @NotBlank @Size(max = 150) String nombreComercial,
            @Size(max = 150) String principioActivo,
            @Size(max = 60) String concentracion,
            @Size(max = 60) String formaFarmaceutica,
            @Size(max = 120) String presentacion,
            Long categoriaId,
            Long laboratorioId,
            @NotNull @DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal precioVenta,
            @NotNull @DecimalMin("0.00") @Digits(integer = 8, fraction = 4) BigDecimal costoReferencia,
            @NotNull @DecimalMin("0.00") @Digits(integer = 3, fraction = 2) BigDecimal impuestoPct,
            boolean requiereReceta,
            boolean controlado,
            @Min(0) int stockMinimo) {
    }

    public record IngresoLoteRequest(
            @NotNull Long productoId,
            @NotBlank @Size(max = 40) String numeroLote,
            @NotNull LocalDate fechaVencimiento,
            @NotNull @Min(1) Integer cantidad,
            @NotNull @DecimalMin("0.00") @Digits(integer = 8, fraction = 4) BigDecimal costoUnitario) {
    }
}
