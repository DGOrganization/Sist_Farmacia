package com.farmacia.pos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

class VentaIntegracionTest extends PruebaIntegracion {

    private long cen;
    private String cajero;

    @BeforeEach
    void preparar() throws Exception {
        cen = sucursalId("CEN");
        cajero = token("cajero.centro");
        asegurarTurno(cajero, cen);
    }

    private void asegurarTurno(String tk, long sucursal) throws Exception {
        int st = mvc.perform(get("/api/cajas/turno-actual").header("Authorization", tk).header("X-Sucursal-Id", sucursal))
                .andReturn().getResponse().getStatus();
        if (st == 204) {
            long caja = jdbc.sql("""
                    SELECT c.id FROM cajas c WHERE c.sucursal_id = :s
                    AND NOT EXISTS (SELECT 1 FROM cajas_turnos t WHERE t.caja_id = c.id AND t.estado = 'ABIERTO')
                    ORDER BY c.id LIMIT 1""").param("s", sucursal).query(Long.class).single();
            mvc.perform(post("/api/cajas/turnos").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"cajaId\":" + caja + ",\"montoApertura\":50.00}")
                            .header("Authorization", tk).header("X-Sucursal-Id", sucursal))
                    .andExpect(status().isCreated());
        }
    }

    private ResultActions vender(String tk, String body) throws Exception {
        return mvc.perform(post("/api/ventas").contentType(MediaType.APPLICATION_JSON).content(body)
                .header("Authorization", tk).header("X-Sucursal-Id", cen));
    }

    private int existencia(long productoId) {
        return jdbc.sql("SELECT existencia FROM inventario_sucursal WHERE sucursal_id = :s AND producto_id = :p")
                .param("s", cen).param("p", productoId).query(Integer.class).single();
    }

    private int sumaLotes(long productoId) {
        return jdbc.sql("SELECT COALESCE(SUM(cantidad),0) FROM lotes WHERE sucursal_id = :s AND producto_id = :p")
                .param("s", cen).param("p", productoId).query(Integer.class).single();
    }

    @Test
    void ventaDescuentaStockFefoYCalculaCambioEIva() throws Exception {
        int antes = existencia(1);
        // Acetaminofén $4.50 x 2 = $9.00; paga $20 en efectivo → cambio $11.00
        String body = """
                {"claveIdempotencia":"%s","items":[{"productoId":1,"cantidad":2}],
                 "pagos":[{"metodo":"EFECTIVO","monto":20.00}]}""".formatted(UUID.randomUUID());
        vender(cajero, body)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.total").value(9.00))
                .andExpect(jsonPath("$.impuesto").value(1.04))
                .andExpect(jsonPath("$.cambio").value(11.00))
                .andExpect(jsonPath("$.numero").value(org.hamcrest.Matchers.startsWith("CEN-T-")));
        assertThat(existencia(1)).isEqualTo(antes - 2);
        assertThat(sumaLotes(1)).isEqualTo(existencia(1));
    }

    @Test
    void asignaPrimeroElLoteQueVenceAntesYOmiteLotesVencidos() throws Exception {
        // Producto 24: lote vencido (no vendible) + dos lotes vigentes con distinto vencimiento.
        jdbc.sql("UPDATE lotes SET cantidad = 0 WHERE sucursal_id = :s AND producto_id = 24").param("s", cen).update();
        jdbc.sql("""
                INSERT INTO lotes (sucursal_id, producto_id, numero_lote, fecha_vencimiento, cantidad, costo_unitario) VALUES
                (:s, 24, 'FEFO-VENCIDO', CURRENT_DATE - 5, 10, 1),
                (:s, 24, 'FEFO-TARDE',   CURRENT_DATE + 400, 10, 1),
                (:s, 24, 'FEFO-PRONTO',  CURRENT_DATE + 30, 2, 1)""").param("s", cen).update();
        jdbc.sql("UPDATE inventario_sucursal SET existencia = 22 WHERE sucursal_id = :s AND producto_id = 24")
                .param("s", cen).update();

        String body = """
                {"claveIdempotencia":"%s","items":[{"productoId":24,"cantidad":3}],
                 "pagos":[{"metodo":"EFECTIVO","monto":50}]}""".formatted(UUID.randomUUID());
        vender(cajero, body)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.lineas[0].lotes[0].numeroLote").value("FEFO-PRONTO"))
                .andExpect(jsonPath("$.lineas[0].lotes[0].cantidad").value(2))
                .andExpect(jsonPath("$.lineas[0].lotes[1].numeroLote").value("FEFO-TARDE"))
                .andExpect(jsonPath("$.lineas[0].lotes[1].cantidad").value(1));
        int vencido = jdbc.sql("SELECT cantidad FROM lotes WHERE numero_lote = 'FEFO-VENCIDO'").query(Integer.class).single();
        assertThat(vencido).isEqualTo(10);
    }

    @Test
    void mismaClaveDeIdempotenciaNoDuplicaLaVenta() throws Exception {
        String body = """
                {"claveIdempotencia":"%s","items":[{"productoId":10,"cantidad":1}],
                 "pagos":[{"metodo":"TARJETA","monto":2.75,"referencia":"VOUCHER-1"}]}""".formatted(UUID.randomUUID());
        int antes = existencia(10);
        String r1 = vender(cajero, body).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String r2 = vender(cajero, body).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        assertThat(leer(r1).get("id").asLong()).isEqualTo(leer(r2).get("id").asLong());
        assertThat(existencia(10)).isEqualTo(antes - 1);
    }

    @Test
    void stockInsuficienteRevierteTodaLaVenta() throws Exception {
        int antes1 = existencia(1);
        String body = """
                {"claveIdempotencia":"%s","items":[{"productoId":1,"cantidad":1},{"productoId":3,"cantidad":9000}],
                 "pagos":[{"metodo":"EFECTIVO","monto":100000}]}""".formatted(UUID.randomUUID());
        vender(cajero, body).andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("STOCK_INSUFICIENTE"));
        assertThat(existencia(1)).isEqualTo(antes1);
    }

    @Test
    void productoConRecetaExigeNumeroDeReceta() throws Exception {
        String body = """
                {"claveIdempotencia":"%s","items":[{"productoId":6,"cantidad":1}],
                 "pagos":[{"metodo":"EFECTIVO","monto":10}]}""".formatted(UUID.randomUUID());
        vender(cajero, body).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("RECETA_REQUERIDA"));
    }

    @Test
    void pagoInsuficienteSeRechaza() throws Exception {
        String body = """
                {"claveIdempotencia":"%s","items":[{"productoId":1,"cantidad":1}],
                 "pagos":[{"metodo":"EFECTIVO","monto":1.00}]}""".formatted(UUID.randomUUID());
        vender(cajero, body).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("PAGO_INSUFICIENTE"));
    }

    @Test
    void anulacionRestauraStockYSoloSupervisorPuedeAnular() throws Exception {
        int antes = existencia(13);
        String body = """
                {"claveIdempotencia":"%s","items":[{"productoId":13,"cantidad":3}],
                 "pagos":[{"metodo":"EFECTIVO","monto":20}]}""".formatted(UUID.randomUUID());
        long id = leer(vender(cajero, body).andExpect(status().isCreated()).andReturn().getResponse()
                .getContentAsString()).get("id").asLong();
        assertThat(existencia(13)).isEqualTo(antes - 3);

        String motivo = "{\"motivo\":\"Cliente desistió de la compra\"}";
        mvc.perform(post("/api/ventas/" + id + "/anular").contentType(MediaType.APPLICATION_JSON).content(motivo)
                        .header("Authorization", cajero).header("X-Sucursal-Id", cen))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/ventas/" + id + "/anular").contentType(MediaType.APPLICATION_JSON).content(motivo)
                        .header("Authorization", token("encargado.centro")).header("X-Sucursal-Id", cen))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("ANULADA"));
        assertThat(existencia(13)).isEqualTo(antes);
        assertThat(sumaLotes(13)).isEqualTo(antes);
    }

    @Test
    void sinTurnoAbiertoNoSePuedeVender() throws Exception {
        long esc = sucursalId("ESC");
        String tk = token("cajero.escalon");
        mvc.perform(post("/api/ventas").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"claveIdempotencia":"%s","items":[{"productoId":1,"cantidad":1}],
                                 "pagos":[{"metodo":"EFECTIVO","monto":10}]}""".formatted(UUID.randomUUID()))
                        .header("Authorization", tk).header("X-Sucursal-Id", esc))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("TURNO_REQUERIDO"));
    }

    @Test
    void ventasConcurrentesNoSobrevendenElUltimoStock() throws Exception {
        // Deja exactamente 3 unidades del producto 30 en un solo lote vigente.
        jdbc.sql("UPDATE lotes SET cantidad = 0 WHERE sucursal_id = :s AND producto_id = 30").param("s", cen).update();
        jdbc.sql("""
                UPDATE lotes SET cantidad = 3, fecha_vencimiento = CURRENT_DATE + 300
                WHERE id = (SELECT MIN(id) FROM lotes WHERE sucursal_id = :s AND producto_id = 30)""")
                .param("s", cen).update();
        jdbc.sql("UPDATE inventario_sucursal SET existencia = 3 WHERE sucursal_id = :s AND producto_id = 30")
                .param("s", cen).update();

        String tkEncargado = token("encargado.centro");
        asegurarTurno(tkEncargado, cen);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        List<Callable<Integer>> tareas = new ArrayList<>();
        for (String tk : List.of(cajero, tkEncargado)) {
            tareas.add(() -> vender(tk, """
                    {"claveIdempotencia":"%s","items":[{"productoId":30,"cantidad":2}],
                     "pagos":[{"metodo":"EFECTIVO","monto":10}]}""".formatted(UUID.randomUUID()))
                    .andReturn().getResponse().getStatus());
        }
        List<Integer> estados = new ArrayList<>();
        for (Future<Integer> f : pool.invokeAll(tareas)) {
            estados.add(f.get());
        }
        pool.shutdown();
        assertThat(estados).containsExactlyInAnyOrder(201, 409);
        assertThat(existencia(30)).isEqualTo(1);
        assertThat(sumaLotes(30)).isEqualTo(1);
    }
}
