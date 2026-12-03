package com.farmacia.pos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import com.fasterxml.jackson.databind.JsonNode;

class DevolucionIntegracionTest extends PruebaIntegracion {

    private long cen;
    private String cajero;
    private String encargado;

    @BeforeEach
    void preparar() throws Exception {
        cen = sucursalId("CEN");
        cajero = token("cajero.centro");
        encargado = token("encargado.centro");
        asegurarTurno(cajero);
        asegurarTurno(encargado);
    }

    private void asegurarTurno(String tk) throws Exception {
        int st = mvc.perform(get("/api/cajas/turno-actual").header("Authorization", tk).header("X-Sucursal-Id", cen))
                .andReturn().getResponse().getStatus();
        if (st == 204) {
            long caja = jdbc.sql("""
                    SELECT c.id FROM cajas c WHERE c.sucursal_id = :s
                    AND NOT EXISTS (SELECT 1 FROM cajas_turnos t WHERE t.caja_id = c.id AND t.estado = 'ABIERTO')
                    ORDER BY c.id LIMIT 1""").param("s", cen).query(Long.class).single();
            postJson("/api/cajas/turnos", tk, "{\"cajaId\":" + caja + ",\"montoApertura\":100.00}")
                    .andExpect(status().isCreated());
        }
    }

    private ResultActions postJson(String url, String tk, String body) throws Exception {
        return mvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(body)
                .header("Authorization", tk).header("X-Sucursal-Id", cen));
    }

    private JsonNode vender(long producto, int cantidad, String descuento) throws Exception {
        String body = """
                {"claveIdempotencia":"%s","items":[{"productoId":%d,"cantidad":%d,"descuentoPct":%s}],
                 "pagos":[{"metodo":"EFECTIVO","monto":500}]}""".formatted(UUID.randomUUID(), producto, cantidad, descuento);
        return leer(postJson("/api/ventas", cajero, body).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());
    }

    private int existencia(long producto) {
        return jdbc.sql("SELECT existencia FROM inventario_sucursal WHERE sucursal_id = :s AND producto_id = :p")
                .param("s", cen).param("p", producto).query(Integer.class).single();
    }

    private int sumaLotes(long producto) {
        return jdbc.sql("SELECT COALESCE(SUM(cantidad),0) FROM lotes WHERE sucursal_id = :s AND producto_id = :p")
                .param("s", cen).param("p", producto).query(Integer.class).single();
    }

    @Test
    void devolucionesParcialesReintegranStockYSumanExactamenteLoCobrado() throws Exception {
        int antes = existencia(14);
        // Suero $1.95 × 3 con 10 % de descuento: bruto 5.85, desc 0.59 (redondeo), total 5.26.
        JsonNode v = vender(14, 3, "10");
        long id = v.get("id").asLong();
        BigDecimal totalVenta = v.get("total").decimalValue();
        assertThat(totalVenta).isEqualByComparingTo("5.26");

        long egresosAntes = jdbc.sql("SELECT COUNT(*) FROM movimientos_caja WHERE devolucion_id IS NOT NULL")
                .query(Long.class).single();
        JsonNode d1 = leer(postJson("/api/ventas/" + id + "/devoluciones", encargado, """
                {"motivo":"Cliente compró de más","metodoReembolso":"EFECTIVO",
                 "items":[{"productoId":14,"cantidad":1,"reintegrar":true}]}""")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.lineas[0].cantidadDevuelta").value(1))
                .andExpect(jsonPath("$.devoluciones[0].numero").value(org.hamcrest.Matchers.startsWith("CEN-D-")))
                .andReturn().getResponse().getContentAsString());
        assertThat(existencia(14)).isEqualTo(antes - 2);
        assertThat(jdbc.sql("SELECT COUNT(*) FROM movimientos_caja WHERE devolucion_id IS NOT NULL")
                .query(Long.class).single()).isEqualTo(egresosAntes + 1);

        JsonNode d2 = leer(postJson("/api/ventas/" + id + "/devoluciones", encargado, """
                {"motivo":"Devuelve el resto","metodoReembolso":"EFECTIVO",
                 "items":[{"productoId":14,"cantidad":2,"reintegrar":true}]}""")
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());
        assertThat(d2.get("totalDevuelto").decimalValue()).isEqualByComparingTo(totalVenta);
        assertThat(existencia(14)).isEqualTo(antes);
        assertThat(sumaLotes(14)).isEqualTo(existencia(14));
        assertThat(d1.get("totalDevuelto").decimalValue()).isLessThan(totalVenta);

        // Ya no queda nada por devolver.
        postJson("/api/ventas/" + id + "/devoluciones", encargado, """
                {"motivo":"Intento extra","metodoReembolso":"EFECTIVO","items":[{"productoId":14,"cantidad":1,"reintegrar":true}]}""")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("CANTIDAD_EXCEDIDA"));
    }

    @Test
    void productoNoAptoQuedaComoMermaSinReingresarAlInventario() throws Exception {
        int antes = existencia(13);
        long id = vender(13, 2, "0").get("id").asLong();
        postJson("/api/ventas/" + id + "/devoluciones", encargado, """
                {"motivo":"Empaque dañado","metodoReembolso":"TARJETA","referencia":"REV-01",
                 "items":[{"productoId":13,"cantidad":2,"reintegrar":false}]}""")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.devoluciones[0].lineas[0].reintegrado").value(false));
        assertThat(existencia(13)).isEqualTo(antes - 2);
    }

    @Test
    void cajeroNoRegistraDevolucionesYVentaDevueltaNoSeAnula() throws Exception {
        long id = vender(10, 2, "0").get("id").asLong();
        String body = """
                {"motivo":"Prueba de permisos","metodoReembolso":"EFECTIVO","items":[{"productoId":10,"cantidad":1,"reintegrar":true}]}""";
        postJson("/api/ventas/" + id + "/devoluciones", cajero, body).andExpect(status().isForbidden());
        postJson("/api/ventas/" + id + "/devoluciones", encargado, body).andExpect(status().isCreated());
        postJson("/api/ventas/" + id + "/anular", encargado, "{\"motivo\":\"Ya no se puede anular\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("VENTA_CON_DEVOLUCIONES"));
    }

    @Test
    void descuentoMayorAlPermitidoSeRechaza() throws Exception {
        postJson("/api/ventas", cajero, """
                {"claveIdempotencia":"%s","items":[{"productoId":1,"cantidad":1,"descuentoPct":40}],
                 "pagos":[{"metodo":"EFECTIVO","monto":10}]}""".formatted(UUID.randomUUID()))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("DESCUENTO_EXCEDIDO"));
        mvc.perform(get("/api/ventas/parametros").header("Authorization", cajero).header("X-Sucursal-Id", cen))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.descuentoMaxPct").value(15));
    }
}
