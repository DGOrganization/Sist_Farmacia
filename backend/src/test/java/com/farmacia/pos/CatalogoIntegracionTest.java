package com.farmacia.pos;

import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class CatalogoIntegracionTest extends PruebaIntegracion {

    @Test
    void buscaPorPrincipioActivoSinAcentos() throws Exception {
        mvc.perform(get("/api/productos").param("q", "acido acetil")
                        .header("Authorization", token("cajero.centro"))
                        .header("X-Sucursal-Id", sucursalId("CEN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contenido[0].nombreComercial").value("Aspirina"));
    }

    @Test
    void codigoDeBarrasExactoDevuelveProducto() throws Exception {
        mvc.perform(get("/api/productos/codigo/7401001000011")
                        .header("Authorization", token("cajero.centro"))
                        .header("X-Sucursal-Id", sucursalId("CEN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sku").value("MED-0001"));
    }

    @Test
    void cajeroNoPuedeOperarSucursalNoAsignada() throws Exception {
        mvc.perform(get("/api/productos").param("q", "ibuprofeno")
                        .header("Authorization", token("cajero.centro"))
                        .header("X-Sucursal-Id", sucursalId("ESC")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("ACCESO_DENEGADO"));
    }

    @Test
    void sinCabeceraDeSucursalDevuelve400() throws Exception {
        mvc.perform(get("/api/productos").header("Authorization", token("cajero.centro")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("SUCURSAL_REQUERIDA"));
    }

    @Test
    void detalleOcultaCostosAlCajeroYMuestraExistenciasDeTodasLasSucursales() throws Exception {
        mvc.perform(get("/api/productos/1")
                        .header("Authorization", token("cajero.centro"))
                        .header("X-Sucursal-Id", sucursalId("CEN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.costoReferencia").doesNotExist())
                .andExpect(jsonPath("$.existencias", hasSize(3)));
    }

    @Test
    void encargadoIngresaLoteYAumentaExistencia() throws Exception {
        long cen = sucursalId("CEN");
        int antes = jdbc.sql("SELECT existencia FROM inventario_sucursal WHERE sucursal_id = :s AND producto_id = 3")
                .param("s", cen).query(Integer.class).single();
        String body = """
                {"productoId":3,"numeroLote":"TEST-001","fechaVencimiento":"%s","cantidad":40,"costoUnitario":1.5}
                """.formatted(LocalDate.now().plusYears(1));
        mvc.perform(post("/api/inventario/lotes").contentType(MediaType.APPLICATION_JSON).content(body)
                        .header("Authorization", token("encargado.centro")).header("X-Sucursal-Id", cen))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.loteId").value(greaterThan(0)));
        int despues = jdbc.sql("SELECT existencia FROM inventario_sucursal WHERE sucursal_id = :s AND producto_id = 3")
                .param("s", cen).query(Integer.class).single();
        org.assertj.core.api.Assertions.assertThat(despues).isEqualTo(antes + 40);
    }

    @Test
    void cajeroNoPuedeIngresarLotes() throws Exception {
        String body = """
                {"productoId":3,"numeroLote":"X","fechaVencimiento":"%s","cantidad":1,"costoUnitario":1}
                """.formatted(LocalDate.now().plusYears(1));
        mvc.perform(post("/api/inventario/lotes").contentType(MediaType.APPLICATION_JSON).content(body)
                        .header("Authorization", token("cajero.centro")).header("X-Sucursal-Id", sucursalId("CEN")))
                .andExpect(status().isForbidden());
    }
}
