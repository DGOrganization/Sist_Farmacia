package com.farmacia.pos.catalogo;

import java.net.URI;
import java.util.List;
import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.farmacia.pos.catalogo.CatalogoDtos.Alerta;
import com.farmacia.pos.catalogo.CatalogoDtos.ExistenciaSucursal;
import com.farmacia.pos.catalogo.CatalogoDtos.Opcion;
import com.farmacia.pos.catalogo.CatalogoDtos.ProductoDetalle;
import com.farmacia.pos.catalogo.CatalogoDtos.ProductoRequest;
import com.farmacia.pos.catalogo.CatalogoDtos.ProductoResumen;
import com.farmacia.pos.common.NegocioException;
import com.farmacia.pos.common.Pagina;
import com.farmacia.pos.seguridad.ContextoSucursal;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api")
public class ProductoController {

    private final CatalogoService catalogo;

    public ProductoController(CatalogoService catalogo) {
        this.catalogo = catalogo;
    }

    /**
     * Búsqueda por nombre comercial, principio activo, concentración, presentación, SKU o código de barras.
     * El stock devuelto corresponde a la sucursal activa (X-Sucursal-Id).
     */
    @GetMapping("/productos")
    public Pagina<ProductoResumen> buscar(ContextoSucursal ctx,
                                          @RequestParam(required = false) String q,
                                          @RequestParam(required = false) Long categoriaId,
                                          @RequestParam(required = false) Alerta alerta,
                                          @RequestParam(defaultValue = "0") int pagina,
                                          @RequestParam(defaultValue = "25") int tamano) {
        return catalogo.buscar(ctx, q, categoriaId, alerta, pagina, tamano);
    }

    @GetMapping("/productos/codigo/{codigo}")
    public ProductoResumen porCodigo(ContextoSucursal ctx, @PathVariable String codigo) {
        return catalogo.porCodigo(ctx, codigo)
                .orElseThrow(() -> NegocioException.noEncontrado("No existe un producto con el código " + codigo + "."));
    }

    @GetMapping("/productos/{id}")
    public ProductoDetalle detalle(ContextoSucursal ctx, @PathVariable long id) {
        return catalogo.detalle(ctx, id);
    }

    @GetMapping("/productos/{id}/existencias")
    public List<ExistenciaSucursal> existencias(ContextoSucursal ctx, @PathVariable long id) {
        return catalogo.existencias(ctx, id);
    }

    @PostMapping("/productos")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, Long>> crear(ContextoSucursal ctx, @Valid @RequestBody ProductoRequest req) {
        long id = catalogo.crear(ctx, req);
        return ResponseEntity.created(URI.create("/api/productos/" + id)).body(Map.of("id", id));
    }

    @PutMapping("/productos/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> actualizar(ContextoSucursal ctx, @PathVariable long id,
                                           @Valid @RequestBody ProductoRequest req) {
        catalogo.actualizar(ctx, id, req);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/categorias")
    public List<Opcion> categorias() {
        return catalogo.categorias();
    }

    @GetMapping("/laboratorios")
    public List<Opcion> laboratorios() {
        return catalogo.laboratorios();
    }
}
