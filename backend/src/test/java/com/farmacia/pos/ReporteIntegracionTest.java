package com.farmacia.pos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.fasterxml.jackson.databind.JsonNode;

class ReporteIntegracionTest extends PruebaIntegracion {

    private final String desde = LocalDate.now().minusDays(30).toString();
    private final String hasta = LocalDate.now().toString();

    private MockHttpServletRequestBuilder rep(String ruta, String tk, long sucursal) {
        return get("/api/reportes/" + ruta).param("desde", desde).param("hasta", hasta)
                .header("Authorization", tk).header("X-Sucursal-Id", sucursal);
    }

    private JsonNode json(MockHttpServletRequestBuilder req) throws Exception {
        return leer(mvc.perform(req).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    @Test
    void resumenCuadraConLaSumaDeVentasCompletadas() throws Exception {
        long cen = sucursalId("CEN");
        JsonNode r = json(rep("resumen", token("encargado.centro"), cen));
        BigDecimal esperado = jdbc.sql("""
                SELECT COALESCE(SUM(total),0) FROM ventas WHERE sucursal_id = :s AND estado = 'COMPLETADA'
                AND (creado_en AT TIME ZONE 'America/El_Salvador')::date BETWEEN CAST(:d AS date) AND CAST(:h AS date)""")
                .param("s", cen).param("d", desde).param("h", hasta).query(BigDecimal.class).single();
        assertThat(r.get("actual").get("ventas").asInt()).isPositive();
        assertThat(r.get("actual").get("total").decimalValue()).isEqualByComparingTo(esperado);
        assertThat(r.get("actual").get("totalNeto").decimalValue())
                .isEqualByComparingTo(esperado.subtract(r.get("actual").get("totalDevuelto").decimalValue()));
    }

    @Test
    void serieDiariaYFranjaHorariaCuadranConElResumen() throws Exception {
        long cen = sucursalId("CEN");
        String tk = token("encargado.centro");
        BigDecimal total = json(rep("resumen", tk, cen)).get("actual").get("total").decimalValue();
        JsonNode diarias = json(rep("ventas-diarias", tk, cen));
        assertThat(diarias.get("filas")).hasSize(31);
        assertThat(diarias.get("totales").get("total").decimalValue()).isEqualByComparingTo(total);
        JsonNode franjas = json(rep("franjas-horarias", tk, cen));
        assertThat(franjas.get("filas")).hasSize(24);
        assertThat(franjas.get("totales").get("total").decimalValue()).isEqualByComparingTo(total);
    }

    @Test
    void categoriasYTopProductosPaginadoTotalizanLoVendido() throws Exception {
        long cen = sucursalId("CEN");
        String tk = token("encargado.centro");
        BigDecimal total = json(rep("resumen", tk, cen)).get("actual").get("total").decimalValue();
        JsonNode cat = json(rep("categorias", tk, cen));
        assertThat(cat.get("totales").get("total").decimalValue()).isEqualByComparingTo(total);
        JsonNode pagina = json(rep("top-productos", tk, cen).param("pagina", "1").param("tamano", "5"));
        assertThat(pagina.get("contenido")).hasSize(5);
        assertThat(pagina.get("pagina").asInt()).isEqualTo(1);
        assertThat(pagina.get("total").asLong()).isGreaterThan(5);
        // Los totales son del filtro completo, no de la página.
        assertThat(pagina.get("totales").get("total").decimalValue()).isEqualByComparingTo(total);
    }

    @Test
    void filtroPorSucursalEspecificaRespetaPermisos() throws Exception {
        long cen = sucursalId("CEN");
        long esc = sucursalId("ESC");
        mvc.perform(rep("resumen", token("encargado.centro"), cen).param("sucursalId", String.valueOf(esc)))
                .andExpect(status().isForbidden());
        JsonNode r = json(rep("resumen", token("admin"), cen).param("sucursalId", String.valueOf(esc)));
        assertThat(r.get("alcance").asText()).isEqualTo(String.valueOf(esc));
        BigDecimal esperado = jdbc.sql("""
                SELECT COALESCE(SUM(total),0) FROM ventas WHERE sucursal_id = :s AND estado = 'COMPLETADA'
                AND (creado_en AT TIME ZONE 'America/El_Salvador')::date BETWEEN CAST(:d AS date) AND CAST(:h AS date)""")
                .param("s", esc).param("d", desde).param("h", hasta).query(BigDecimal.class).single();
        assertThat(r.get("actual").get("total").decimalValue()).isEqualByComparingTo(esperado);
    }

    @Test
    void cajeroNoAccedeAReportes() throws Exception {
        mvc.perform(get("/api/reportes/resumen")
                        .header("Authorization", token("cajero.centro")).header("X-Sucursal-Id", sucursalId("CEN")))
                .andExpect(status().isForbidden());
    }

    @Test
    void encargadoNoVeConsolidadoDeCadenaPeroAdminSi() throws Exception {
        mvc.perform(get("/api/reportes/resumen").param("alcance", "CADENA")
                        .header("Authorization", token("encargado.centro")).header("X-Sucursal-Id", sucursalId("CEN")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/reportes/por-sucursal")
                        .header("Authorization", token("admin")).header("X-Sucursal-Id", sucursalId("CEN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.filas", hasSize(3)))
                .andExpect(jsonPath("$.totales.ventas").value(greaterThan(0)));
    }

    @Test
    void cortesYListadoDeVentasPaginadosConTotales() throws Exception {
        long cen = sucursalId("CEN");
        String tk = token("encargado.centro");
        JsonNode cortes = json(rep("cortes", tk, cen).param("tamano", "10"));
        assertThat(cortes.get("contenido").size()).isLessThanOrEqualTo(10);
        assertThat(cortes.get("totales").has("faltantes")).isTrue();
        JsonNode ventas = json(rep("ventas", tk, cen).param("tamano", "25"));
        assertThat(ventas.get("contenido")).hasSize(25);
        assertThat(ventas.get("totales").get("neto").decimalValue()).isPositive();
    }

    @Test
    void exportaCsvConEncabezado() throws Exception {
        String csv = mvc.perform(rep("ventas.csv", token("encargado.centro"), sucursalId("CEN")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(csv).contains("fecha;sucursal;numero;estado").contains("cantidad_devuelta").contains("CEN-T-");
    }
}
