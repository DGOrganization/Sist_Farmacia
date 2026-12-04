package modelo;

import java.sql.SQLException;
import java.util.List;

/** Alertas de inventario: vencidos, agotados, por vencer y bajo el mínimo. */
public final class Alerta_modelo {

    private Alerta_modelo() {
    }

    /** codinv, codigo, producto, bodega, existencia, minimo, vencimiento, diasvence, alerta, prioridad. */
    public static List<Object[]> Listar(int dias) throws SQLException {
        return Consulta.filas("SELECT * FROM obteneralertasinventario(?)", dias);
    }

    /** Días de anticipación para avisar de un vencimiento (Empresa.properties, alertas.dias; 30 por defecto). */
    public static int diasAviso() {
        try {
            String v = new configuracion.Gestionar().Leer("Empresa", "alertas.dias");
            return v == null ? 30 : Math.max(0, Integer.parseInt(v.trim()));
        } catch (NumberFormatException ex) {
            return 30;
        }
    }

    public static void setDiasAviso(int dias) {
        new configuracion.Gestionar().Modificar("Empresa", "alertas.dias", String.valueOf(dias));
    }
}
