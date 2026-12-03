package com.farmacia.pos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

class CajaTransferenciaIntegracionTest extends PruebaIntegracion {

    private ResultActions postJson(String url, String tk, long sucursal, String body) throws Exception {
        return mvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(body)
                .header("Authorization", tk).header("X-Sucursal-Id", sucursal));
    }

    private int existencia(long sucursal, long producto) {
        return jdbc.sql("SELECT existencia FROM inventario_sucursal WHERE sucursal_id = :s AND producto_id = :p")
                .param("s", sucursal).param("p", producto).query(Integer.class).single();
    }

    @Test
    void cierreDeCajaCalculaEfectivoEsperadoYExigeExplicarDiferencias() throws Exception {
        long san = sucursalId("SAN");
        String tk = token("cajero.santaana");
        long caja = jdbc.sql("SELECT id FROM cajas WHERE sucursal_id = :s ORDER BY id LIMIT 1").param("s", san)
                .query(Long.class).single();
        long turno = leer(postJson("/api/cajas/turnos", tk, san, "{\"cajaId\":" + caja + ",\"montoApertura\":40}")
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();

        // Venta 2 x $4.50 = $9.00 en efectivo; ingreso $10; egreso $5 → esperado 40 + 9 + 10 − 5 = 54
        postJson("/api/ventas", tk, san, """
                {"claveIdempotencia":"%s","items":[{"productoId":1,"cantidad":2}],"pagos":[{"metodo":"EFECTIVO","monto":10}]}"""
                .formatted(UUID.randomUUID())).andExpect(status().isCreated());
        postJson("/api/cajas/turnos/" + turno + "/movimientos", tk, san,
                "{\"tipo\":\"INGRESO\",\"monto\":10,\"motivo\":\"Cambio adicional\"}").andExpect(status().isCreated());
        postJson("/api/cajas/turnos/" + turno + "/movimientos", tk, san,
                "{\"tipo\":\"EGRESO\",\"monto\":5,\"motivo\":\"Compra de agua\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.efectivoEsperado").value(54.00));

        postJson("/api/cajas/turnos/" + turno + "/cerrar", tk, san, "{\"efectivoDeclarado\":53}")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("OBSERVACION_REQUERIDA"));
        postJson("/api/cajas/turnos/" + turno + "/cerrar", tk, san,
                "{\"efectivoDeclarado\":53,\"observaciones\":\"Faltante de un dólar\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.turno.estado").value("CERRADO"))
                .andExpect(jsonPath("$.turno.diferencia").value(-1.00));

        // Con el turno cerrado ya no se puede vender.
        postJson("/api/ventas", tk, san, """
                {"claveIdempotencia":"%s","items":[{"productoId":1,"cantidad":1}],"pagos":[{"metodo":"EFECTIVO","monto":10}]}"""
                .formatted(UUID.randomUUID()))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("TURNO_REQUERIDO"));
    }

    @Test
    void transferenciaSolicitadaEnviadaYRecibidaMueveLotesEntreSucursales() throws Exception {
        long cen = sucursalId("CEN");
        long esc = sucursalId("ESC");
        long producto = 12;
        int cenAntes = existencia(cen, producto);
        int escAntes = existencia(esc, producto);
        int cantidad = Math.min(3, cenAntes);
        assertThat(cantidad).isPositive();

        // Escalón (destino) solicita a Centro (origen).
        String tkEsc = token("encargado.escalon");
        long id = leer(postJson("/api/transferencias", tkEsc, esc, """
                {"sucursalOrigenId":%d,"sucursalDestinoId":%d,"items":[{"productoId":%d,"cantidad":%d}]}"""
                .formatted(cen, esc, producto, cantidad))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("SOLICITADA"))
                .andReturn().getResponse().getContentAsString()).get("id").asLong();

        // Escalón no puede enviar (no es el origen).
        postJson("/api/transferencias/" + id + "/enviar", tkEsc, esc, "{}").andExpect(status().isForbidden());

        String tkCen = token("encargado.centro");
        postJson("/api/transferencias/" + id + "/enviar", tkCen, cen, "{}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("ENVIADA"))
                .andExpect(jsonPath("$.lineas[0].lotes[0].numeroLote").exists());
        assertThat(existencia(cen, producto)).isEqualTo(cenAntes - cantidad);
        assertThat(existencia(esc, producto)).isEqualTo(escAntes); // en tránsito

        // Un cajero no gestiona transferencias.
        mvc.perform(post("/api/transferencias/" + id + "/recibir")
                        .header("Authorization", token("cajero.escalon")).header("X-Sucursal-Id", esc))
                .andExpect(status().isForbidden());

        mvc.perform(post("/api/transferencias/" + id + "/recibir").header("Authorization", tkEsc).header("X-Sucursal-Id", esc))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("RECIBIDA"));
        assertThat(existencia(esc, producto)).isEqualTo(escAntes + cantidad);
        int lotesEsc = jdbc.sql("SELECT COALESCE(SUM(cantidad),0) FROM lotes WHERE sucursal_id = :s AND producto_id = :p")
                .param("s", esc).param("p", producto).query(Integer.class).single();
        assertThat(lotesEsc).isEqualTo(existencia(esc, producto));

        // Ya recibida: no se puede cancelar.
        mvc.perform(post("/api/transferencias/" + id + "/cancelar").header("Authorization", tkEsc).header("X-Sucursal-Id", esc))
                .andExpect(status().isConflict());
        mvc.perform(get("/api/transferencias").param("direccion", "ENTRANTES")
                        .header("Authorization", tkEsc).header("X-Sucursal-Id", esc))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].numero").value(org.hamcrest.Matchers.startsWith("TR-ESC-")));
    }

    @Test
    void envioConStockInsuficienteNoDescuentaNada() throws Exception {
        long cen = sucursalId("CEN");
        long san = sucursalId("SAN");
        int antes = existencia(cen, 2);
        String tkCen = token("encargado.centro");
        long id = leer(postJson("/api/transferencias", tkCen, cen, """
                {"sucursalOrigenId":%d,"sucursalDestinoId":%d,"items":[{"productoId":2,"cantidad":1},{"productoId":5,"cantidad":99000}]}"""
                .formatted(cen, san)).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString())
                .get("id").asLong();
        postJson("/api/transferencias/" + id + "/enviar", tkCen, cen, "{}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("STOCK_INSUFICIENTE"));
        assertThat(existencia(cen, 2)).isEqualTo(antes);
        mvc.perform(post("/api/transferencias/" + id + "/cancelar").header("Authorization", tkCen).header("X-Sucursal-Id", cen))
                .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("CANCELADA"));
    }
}
