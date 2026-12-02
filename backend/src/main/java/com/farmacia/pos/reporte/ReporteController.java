package com.farmacia.pos.reporte;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.farmacia.pos.config.AppProperties;
import com.farmacia.pos.reporte.ReporteService.Alcance;
import com.farmacia.pos.reporte.ReporteService.CajeroTotal;
import com.farmacia.pos.reporte.ReporteService.CorteCaja;
import com.farmacia.pos.reporte.ReporteService.Filtro;
import com.farmacia.pos.reporte.ReporteService.InventarioValorizado;
import com.farmacia.pos.reporte.ReporteService.MetodoPagoTotal;
import com.farmacia.pos.reporte.ReporteService.ProductoTop;
import com.farmacia.pos.reporte.ReporteService.ResumenComparado;
import com.farmacia.pos.reporte.ReporteService.SucursalTotal;
import com.farmacia.pos.reporte.ReporteService.VentaDiaria;
import com.farmacia.pos.seguridad.ContextoSucursal;

import jakarta.servlet.http.HttpServletResponse;

/**
 * Reportes de control de ventas. Parámetros comunes: desde, hasta (por defecto los últimos 30 días)
 * y alcance=SUCURSAL|CADENA (CADENA solo ADMIN).
 */
@RestController
@RequestMapping("/api/reportes")
@PreAuthorize("hasAnyRole('ADMIN','ENCARGADO')")
public class ReporteController {

    private final ReporteService reportes;
    private final AppProperties props;

    public ReporteController(ReporteService reportes, AppProperties props) {
        this.reportes = reportes;
        this.props = props;
    }

    private Filtro filtro(LocalDate desde, LocalDate hasta, Alcance alcance) {
        LocalDate h = hasta != null ? hasta : LocalDate.now(props.zona());
        LocalDate d = desde != null ? desde : h.minusDays(29);
        return new Filtro(d, h, alcance != null ? alcance : Alcance.SUCURSAL);
    }

    @GetMapping("/resumen")
    public ResumenComparado resumen(ContextoSucursal ctx,
                                    @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                                    @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
                                    @RequestParam(required = false) Alcance alcance) {
        return reportes.resumen(ctx, filtro(desde, hasta, alcance));
    }

    @GetMapping("/ventas-diarias")
    public List<VentaDiaria> ventasDiarias(ContextoSucursal ctx,
                                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
                                           @RequestParam(required = false) Alcance alcance) {
        return reportes.ventasDiarias(ctx, filtro(desde, hasta, alcance));
    }

    @GetMapping("/metodos-pago")
    public List<MetodoPagoTotal> metodosPago(ContextoSucursal ctx,
                                             @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                                             @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
                                             @RequestParam(required = false) Alcance alcance) {
        return reportes.metodosPago(ctx, filtro(desde, hasta, alcance));
    }

    @GetMapping("/top-productos")
    public List<ProductoTop> topProductos(ContextoSucursal ctx,
                                          @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                                          @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
                                          @RequestParam(required = false) Alcance alcance,
                                          @RequestParam(defaultValue = "TOTAL") String orden,
                                          @RequestParam(defaultValue = "10") int limite) {
        return reportes.topProductos(ctx, filtro(desde, hasta, alcance), orden, limite);
    }

    @GetMapping("/por-sucursal")
    @PreAuthorize("hasRole('ADMIN')")
    public List<SucursalTotal> porSucursal(ContextoSucursal ctx,
                                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        return reportes.porSucursal(ctx, filtro(desde, hasta, Alcance.CADENA));
    }

    @GetMapping("/por-cajero")
    public List<CajeroTotal> porCajero(ContextoSucursal ctx,
                                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
                                       @RequestParam(required = false) Alcance alcance) {
        return reportes.porCajero(ctx, filtro(desde, hasta, alcance));
    }

    @GetMapping("/inventario-valorizado")
    public List<InventarioValorizado> inventario(ContextoSucursal ctx, @RequestParam(required = false) Alcance alcance) {
        return reportes.inventarioValorizado(ctx, alcance != null ? alcance : Alcance.SUCURSAL);
    }

    @GetMapping("/cortes")
    public List<CorteCaja> cortes(ContextoSucursal ctx,
                                  @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                                  @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
                                  @RequestParam(required = false) Alcance alcance) {
        return reportes.cortes(ctx, filtro(desde, hasta, alcance));
    }

    @GetMapping("/ventas.csv")
    public void exportar(ContextoSucursal ctx,
                         @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                         @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
                         @RequestParam(required = false) Alcance alcance,
                         HttpServletResponse response) throws IOException {
        Filtro f = filtro(desde, hasta, alcance);
        response.setContentType("text/csv");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setHeader(HttpHeaders.CONTENT_DISPOSITION,
                "attachment; filename=\"ventas_" + f.desde() + "_" + f.hasta() + ".csv\"");
        reportes.exportarCsv(ctx, f, response.getWriter());
    }
}
