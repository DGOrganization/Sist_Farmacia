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

class ReporteIntegracionTest extends PruebaIntegracion {

    private final String desde = LocalDate.now().minusDays(30).toString();
    private final String hasta = LocalDate.now().toString();

    @Test
    void resumenCuadraConLaSumaDeVentasCompletadas() throws Exception {
        long cen = sucursalId("CEN");
        String body = mvc.perform(get("/api/reportes/resumen").param("desde", desde).param("hasta", hasta)
                        .header("Authorization", token("encargado.centro")).header("X-Sucursal-Id", cen))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.actual.ventas").value(greaterThan(0)))
                .andReturn().getResponse().getContentAsString();
        BigDecimal esperado = jdbc.sql("""
                SELECT COALESCE(SUM(total),0) FROM ventas WHERE sucursal_id = :s AND estado = 'COMPLETADA'
                AND (creado_en AT TIME ZONE 'America/El_Salvador')::date BETWEEN CAST(:d AS date) AND CAST(:h AS date)""")
                .param("s", cen).param("d", desde).param("h", hasta).query(BigDecimal.class).single();
        assertThat(leer(body).get("actual").get("total").decimalValue()).isEqualByComparingTo(esperado);
    }

    @Test
    void serieDiariaIncluyeTodosLosDiasDelRango() throws Exception {
        mvc.perform(get("/api/reportes/ventas-diarias").param("desde", desde).param("hasta", hasta)
                        .header("Authorization", token("encargado.centro")).header("X-Sucursal-Id", sucursalId("CEN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(31)));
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
                .andExpect(jsonPath("$", hasSize(3)));
    }

    @Test
    void exportaCsvConEncabezado() throws Exception {
        String csv = mvc.perform(get("/api/reportes/ventas.csv").param("desde", desde).param("hasta", hasta)
                        .header("Authorization", token("encargado.centro")).header("X-Sucursal-Id", sucursalId("CEN")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(csv).contains("fecha;sucursal;numero;estado").contains("CEN-T-");
    }
}
