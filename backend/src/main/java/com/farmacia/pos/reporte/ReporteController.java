package com.farmacia.pos.reporte;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.springframework.http.HttpHeaders;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.farmacia.pos.reporte.ReporteDtos.CajeroTotal;
import com.farmacia.pos.reporte.ReporteDtos.CategoriaTotal;
import com.farmacia.pos.reporte.ReporteDtos.CorteCaja;
import com.farmacia.pos.reporte.ReporteDtos.Filtro;
import com.farmacia.pos.reporte.ReporteDtos.FiltroParams;
import com.farmacia.pos.reporte.ReporteDtos.FranjaHoraria;
import com.farmacia.pos.reporte.ReporteDtos.InventarioValorizado;
import com.farmacia.pos.reporte.ReporteDtos.MetodoPagoTotal;
import com.farmacia.pos.reporte.ReporteDtos.PaginaReporte;
import com.farmacia.pos.reporte.ReporteDtos.ProductoTop;
import com.farmacia.pos.reporte.ReporteDtos.ResumenComparado;
import com.farmacia.pos.reporte.ReporteDtos.SucursalTotal;
import com.farmacia.pos.reporte.ReporteDtos.TablaReporte;
import com.farmacia.pos.reporte.ReporteDtos.VentaDiaria;
import com.farmacia.pos.reporte.ReporteDtos.VentaListado;
import com.farmacia.pos.seguridad.ContextoSucursal;

import jakarta.servlet.http.HttpServletResponse;

/**
 * Reportes de control de ventas. Filtro común por query string:
 * {@code desde}, {@code hasta} (por defecto últimos 30 días), {@code alcance=CADENA} (todas, solo ADMIN)
 * o {@code sucursalId} (una sucursal a la que el usuario tenga acceso; por defecto la activa).
 * Las tablas largas aceptan {@code pagina} y {@code tamano} y devuelven totales del filtro completo.
 */
@RestController
@RequestMapping("/api/reportes")
@PreAuthorize("hasAnyRole('ADMIN','ENCARGADO')")
public class ReporteController {

    private final ReporteService reportes;

    public ReporteController(ReporteService reportes) {
        this.reportes = reportes;
    }

    @GetMapping("/resumen")
    public ResumenComparado resumen(ContextoSucursal ctx, @ModelAttribute FiltroParams f) {
        return reportes.resumen(ctx, f);
    }

    @GetMapping("/ventas-diarias")
    public TablaReporte<VentaDiaria> ventasDiarias(ContextoSucursal ctx, @ModelAttribute FiltroParams f) {
        return reportes.ventasDiarias(ctx, f);
    }

    @GetMapping("/franjas-horarias")
    public TablaReporte<FranjaHoraria> franjasHorarias(ContextoSucursal ctx, @ModelAttribute FiltroParams f) {
        return reportes.franjasHorarias(ctx, f);
    }

    @GetMapping("/metodos-pago")
    public TablaReporte<MetodoPagoTotal> metodosPago(ContextoSucursal ctx, @ModelAttribute FiltroParams f) {
        return reportes.metodosPago(ctx, f);
    }

    @GetMapping("/categorias")
    public TablaReporte<CategoriaTotal> categorias(ContextoSucursal ctx, @ModelAttribute FiltroParams f) {
        return reportes.categorias(ctx, f);
    }

    @GetMapping("/por-sucursal")
    @PreAuthorize("hasRole('ADMIN')")
    public TablaReporte<SucursalTotal> porSucursal(ContextoSucursal ctx, @ModelAttribute FiltroParams f) {
        return reportes.porSucursal(ctx, f);
    }

    @GetMapping("/inventario-valorizado")
    public TablaReporte<InventarioValorizado> inventario(ContextoSucursal ctx, @ModelAttribute FiltroParams f) {
        return reportes.inventarioValorizado(ctx, f);
    }

    @GetMapping("/top-productos")
    public PaginaReporte<ProductoTop> topProductos(ContextoSucursal ctx, @ModelAttribute FiltroParams f,
                                                   @RequestParam(defaultValue = "TOTAL") String orden,
                                                   @RequestParam(defaultValue = "0") int pagina,
                                                   @RequestParam(defaultValue = "10") int tamano) {
        return reportes.topProductos(ctx, f, orden, pagina, tamano);
    }

    @GetMapping("/por-cajero")
    public PaginaReporte<CajeroTotal> porCajero(ContextoSucursal ctx, @ModelAttribute FiltroParams f,
                                                @RequestParam(defaultValue = "0") int pagina,
                                                @RequestParam(defaultValue = "20") int tamano) {
        return reportes.porCajero(ctx, f, pagina, tamano);
    }

    @GetMapping("/cortes")
    public PaginaReporte<CorteCaja> cortes(ContextoSucursal ctx, @ModelAttribute FiltroParams f,
                                           @RequestParam(defaultValue = "false") boolean soloDiferencias,
                                           @RequestParam(defaultValue = "0") int pagina,
                                           @RequestParam(defaultValue = "20") int tamano) {
        return reportes.cortes(ctx, f, soloDiferencias, pagina, tamano);
    }

    @GetMapping("/ventas")
    public PaginaReporte<VentaListado> ventas(ContextoSucursal ctx, @ModelAttribute FiltroParams f,
                                              @RequestParam(defaultValue = "0") int pagina,
                                              @RequestParam(defaultValue = "25") int tamano) {
        return reportes.ventas(ctx, f, pagina, tamano);
    }

    @GetMapping("/ventas.csv")
    public void exportar(ContextoSucursal ctx, @ModelAttribute FiltroParams f, HttpServletResponse response)
            throws IOException {
        Filtro r = reportes.resolver(ctx, f);
        response.setContentType("text/csv");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setHeader(HttpHeaders.CONTENT_DISPOSITION,
                "attachment; filename=\"ventas_" + r.desde() + "_" + r.hasta() + ".csv\"");
        reportes.exportarCsv(ctx, f, response.getWriter());
    }
}
