package com.farmacia.pos.inventario;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.farmacia.pos.catalogo.CatalogoDtos.IngresoLoteRequest;
import com.farmacia.pos.catalogo.CatalogoDtos.ResumenAlertas;
import com.farmacia.pos.catalogo.CatalogoService;
import com.farmacia.pos.seguridad.ContextoSucursal;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/inventario")
public class InventarioController {

    private final InventarioService inventario;
    private final CatalogoService catalogo;

    public InventarioController(InventarioService inventario, CatalogoService catalogo) {
        this.inventario = inventario;
        this.catalogo = catalogo;
    }

    /** Conteo de alertas de la sucursal activa: agotados, stock bajo, por vencer, vencidos. */
    @GetMapping("/alertas")
    public ResumenAlertas alertas(ContextoSucursal ctx) {
        return catalogo.resumenAlertas(ctx);
    }

    @PostMapping("/lotes")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN','ENCARGADO')")
    public Map<String, Long> ingresarLote(ContextoSucursal ctx, @Valid @RequestBody IngresoLoteRequest req) {
        return Map.of("loteId", inventario.ingresarLote(ctx, req));
    }
}
