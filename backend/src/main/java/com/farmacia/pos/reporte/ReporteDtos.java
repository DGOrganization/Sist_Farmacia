package com.farmacia.pos.reporte;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

import org.springframework.format.annotation.DateTimeFormat;

public final class ReporteDtos {

    private ReporteDtos() {
    }

    public enum Alcance { SUCURSAL, CADENA }

    /**
     * Filtro común (se enlaza desde la query string).
     * alcance=CADENA → todas las sucursales (solo ADMIN). Si no, {@code sucursalId} (validada contra los
     * permisos del usuario) o, en su defecto, la sucursal activa.
     */
    public record FiltroParams(
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            Alcance alcance,
            Long sucursalId) {
    }

    /** Filtro ya validado: sid = -1 significa todas las sucursales. */
    public record Filtro(LocalDate desde, LocalDate hasta, long sid) {
    }

    /** Tabla completa con su fila de totales calculada en el servidor (montos exactos en BigDecimal). */
    public record TablaReporte<T>(List<T> filas, Map<String, Object> totales) {
    }

    /** Página de una tabla larga; los totales corresponden a TODO el filtro, no solo a la página. */
    public record PaginaReporte<T>(List<T> contenido, int pagina, int tamano, long total, Map<String, Object> totales) {
    }

    public record Resumen(int ventas, int anuladas, BigDecimal totalAnulado, int unidades, BigDecimal total,
                          BigDecimal impuesto, BigDecimal descuento, int devoluciones, BigDecimal totalDevuelto,
                          BigDecimal totalNeto, BigDecimal ventaNeta, BigDecimal costo, BigDecimal margenBruto,
                          BigDecimal margenPct, BigDecimal ticketPromedio) {
    }

    public record ResumenComparado(Resumen actual, Resumen anterior, LocalDate anteriorDesde, LocalDate anteriorHasta,
                                   String alcance) {
    }

    public record VentaDiaria(LocalDate fecha, int ventas, BigDecimal total, BigDecimal devuelto, BigDecimal neto) {
    }

    public record FranjaHoraria(int hora, int ventas, BigDecimal total, BigDecimal ticketPromedio) {
    }

    public record MetodoPagoTotal(String metodo, int transacciones, BigDecimal total) {
    }

    public record CategoriaTotal(String categoria, int productos, int unidades, BigDecimal total, BigDecimal margen,
                                 BigDecimal participacionPct) {
    }

    public record ProductoTop(long productoId, String sku, String nombreComercial, String presentacion,
                              String categoria, int unidades, BigDecimal total, BigDecimal margen) {
    }

    public record SucursalTotal(long sucursalId, String codigo, String nombre, int ventas, BigDecimal total,
                                BigDecimal devuelto, BigDecimal ticketPromedio, BigDecimal margenBruto) {
    }

    public record CajeroTotal(String cajero, String sucursal, int ventas, int anuladas, BigDecimal total) {
    }

    public record InventarioValorizado(long sucursalId, String codigo, String nombre, int productos, int unidades,
                                       BigDecimal valorCosto, BigDecimal valorVenta, int unidadesPorVencer,
                                       BigDecimal valorPorVencer, int unidadesVencidas, BigDecimal valorVencido) {
    }

    public record CorteCaja(long turnoId, String sucursal, String caja, String cajero, OffsetDateTime abiertoEn,
                            OffsetDateTime cerradoEn, BigDecimal efectivoEsperado, BigDecimal efectivoDeclarado,
                            BigDecimal diferencia, String observaciones) {
    }

    public record VentaListado(long id, OffsetDateTime creadoEn, String sucursal, String numero, String tipoDocumento,
                               String estado, String cajero, String metodos, int articulos, BigDecimal total,
                               BigDecimal devuelto) {
    }
}
