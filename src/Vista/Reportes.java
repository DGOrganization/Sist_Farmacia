package Vista;

import java.awt.Color;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.function.Function;

/**
 * Definición de los reportes (menú Reportes y Consultas &gt; Movimientos): qué filtros piden, qué
 * función de la base de datos llaman, sus columnas y qué columnas se suman.
 */
public final class Reportes {

    private Reportes() {
    }

    /** Valores de los filtros de la pantalla (null = todos). */
    public record Filtros(LocalDate desde, LocalDate hasta, Integer bodega, Integer categoria, Integer producto) {
    }

    /** @param sumar se totaliza al pie del reporte */
    public record Columna(String nombre, Class<?> tipo, boolean sumar) {
    }

    /**
     * Una forma de ver el reporte.
     *
     * @param anulada columna con el estado ("Anulada" no suma en los totales y se marca en rojo), o -1
     */
    public record Vista(String nombre, String titulo, String sql, Function<Filtros, Object[]> parametros,
            boolean periodo, boolean bodega, boolean categoria, boolean producto, boolean horizontal,
            List<Columna> columnas, int anulada, Function<Object[], Color> color) {

        public String[] nombres() {
            return columnas.stream().map(Columna::nombre).toArray(String[]::new);
        }

        public Class<?>[] tipos() {
            return columnas.stream().map(Columna::tipo).toArray(Class<?>[]::new);
        }

        @Override
        public String toString() {
            return nombre;
        }
    }

    private static Columna t(String nombre) {
        return new Columna(nombre, String.class, false);
    }

    private static Columna n(String nombre) {
        return new Columna(nombre, BigDecimal.class, false);
    }

    private static Columna s(String nombre) {
        return new Columna(nombre, BigDecimal.class, true);
    }

    private static Columna e(String nombre, boolean sumar) {
        return new Columna(nombre, Integer.class, sumar);
    }

    private static Columna f(String nombre) {
        return new Columna(nombre, LocalDate.class, false);
    }

    private static Columna fh(String nombre) {
        return new Columna(nombre, LocalDateTime.class, false);
    }

    private static Object[] periodo(Filtros f) {
        return new Object[]{f.desde(), f.hasta()};
    }

    static final Color ROJO = new Color(0xE5, 0x39, 0x35);
    static final Color AZUL = new Color(0x1E, 0x88, 0xE5);
    static final Color VERDE = new Color(0x43, 0xA0, 0x47);
    static final Color NARANJA = new Color(0xFB, 0x8C, 0x00);

    public static final Vista KARDEX = new Vista("Kárdex detallado", "Kárdex de inventario",
            "SELECT fecha, producto, bodega, tipo, documento, detalle, entrada, salida, saldo, usuario "
            + "FROM obtenerkardex(?::int, ?::date, ?::date)",
            f -> new Object[]{f.producto(), f.desde(), f.hasta()}, true, false, false, true, true,
            List.of(fh("Fecha"), t("Producto"), t("Bodega"), t("Movimiento"), t("Documento"), t("Detalle"),
                    s("Entrada"), s("Salida"), n("Existencia"), t("Usuario")), -1,
            fila -> "Existencia inicial".equals(fila[3]) ? AZUL
            : String.valueOf(fila[3]).startsWith("Anulación") ? NARANJA : null);

    public static final Vista MOVIMIENTOS_RESUMEN = new Vista("Resumen por producto", "Movimientos de inventario",
            "SELECT codigo, producto, bodega, inicial, entradas, salidas, final FROM reportemovimientos(?::date, ?::date, ?::int)",
            f -> new Object[]{f.desde(), f.hasta(), f.bodega()}, true, true, false, false, false,
            List.of(t("Código"), t("Producto"), t("Bodega"), s("Existencia inicial"), s("Entradas"), s("Salidas"),
                    s("Existencia final")), -1, null);

    public static final Vista VENTAS_DOCUMENTO = new Vista("Por documento", "Reporte de ventas",
            "SELECT fecha, documento, numero, cliente, vendedor, caja, subtotal, iva, total, devuelto, estado "
            + "FROM reporteventas(?::date, ?::date)",
            Reportes::periodo, true, false, false, false, true,
            List.of(fh("Fecha"), t("Documento"), t("Número"), t("Cliente"), t("Vendedor"), t("Caja"), s("Subtotal"),
                    s("IVA"), s("Total"), s("Devuelto"), t("Estado")), 10,
            fila -> "Con devolución".equals(fila[10]) ? NARANJA : null);

    public static final Vista VENTAS_PRODUCTO = new Vista("Por producto", "Ventas por producto",
            "SELECT codigo, producto, categoria, cantidad, total, costo, ganancia FROM reporteventasproducto(?::date, ?::date)",
            Reportes::periodo, true, false, false, false, false,
            List.of(t("Código"), t("Producto"), t("Categoría"), s("Cantidad"), s("Vendido"), s("Costo"), s("Ganancia")),
            -1, fila -> fila[6] instanceof BigDecimal g && g.signum() < 0 ? ROJO : null);

    public static final Vista VENTAS_DIA = new Vista("Por día", "Ventas por día",
            "SELECT dia, documentos, anuladas, total, anulado, devuelto, neto FROM reporteventasdia(?::date, ?::date)",
            Reportes::periodo, true, false, false, false, false,
            List.of(f("Día"), e("Documentos", true), e("Anulados", true), s("Total vendido"), s("Total anulado"),
                    s("Devoluciones"), s("Neto")), -1, null);

    public static final Vista COMPRAS = new Vista("Compras", "Reporte de compras",
            "SELECT fecha, factura, proveedor, productos, total, registro, estado FROM reportecompras(?::date, ?::date)",
            Reportes::periodo, true, false, false, false, false,
            List.of(fh("Fecha"), t("Factura"), t("Proveedor"), e("Productos", false), s("Total"), t("Registró"),
                    t("Estado")), 6, null);

    public static final Vista RECETAS = new Vista("Recetas", "Ventas con receta médica",
            "SELECT fecha, documento, producto, cantidad, paciente, dui, medico, jvpm, receta, fechareceta, vendedor, estado "
            + "FROM reporterecetas(?::date, ?::date)",
            Reportes::periodo, true, false, false, false, true,
            List.of(fh("Fecha"), t("Documento"), t("Producto"), s("Cantidad"), t("Paciente"), t("DUI"), t("Médico"),
                    t("JVPM"), t("N° receta"), f("Fecha receta"), t("Vendedor"), t("Estado")), 11, null);

    public static final Vista CORTES = new Vista("Cortes de caja", "Reporte de cortes de caja",
            "SELECT turno, caja, apertura, cierre, abrio, cerro, fondo, ventas, devoluciones, entradas, salidas, "
            + "esperado, contado, diferencia, estado FROM reportecortes(?::date, ?::date)",
            Reportes::periodo, true, false, false, false, true,
            List.of(e("Turno", false), t("Caja"), fh("Apertura"), fh("Cierre"), t("Abrió"), t("Cerró"), s("Fondo"),
                    s("Ventas"), s("Devoluciones"), s("Entradas"), s("Salidas"), s("Esperado"), s("Contado"),
                    s("Diferencia"), t("Estado")), -1,
            fila -> fila[13] instanceof BigDecimal d && d.signum() != 0 ? (d.signum() < 0 ? ROJO : NARANJA)
            : "Abierto".equals(fila[14]) ? AZUL : null);

    public static final Vista BODEGAS = new Vista("Bodegas y costos", "Existencias valoradas por bodega",
            "SELECT bodega, codigo, producto, categoria, existencia, costo, valorcosto, precio, valorventa FROM reportebodegas(?::int)",
            f -> new Object[]{f.bodega()}, false, true, false, false, true,
            List.of(t("Bodega"), t("Código"), t("Producto"), t("Categoría"), s("Existencia"), n("Costo unitario"),
                    s("Valor al costo"), n("Precio de venta"), s("Valor a la venta")), -1,
            fila -> fila[5] instanceof BigDecimal c && c.signum() == 0 && fila[4] instanceof BigDecimal x && x.signum() > 0
            ? NARANJA : null);

    public static final Vista PRECIOS = new Vista("Lista de precios", "Lista de precios",
            "SELECT codigo, producto, categoria, bodega, unidad, existencia, precio1, precio2, precio3 FROM reporteprecios(?::int, ?::int)",
            f -> new Object[]{f.bodega(), f.categoria()}, false, true, true, false, false,
            List.of(t("Código"), t("Producto"), t("Categoría"), t("Bodega"), t("Unidad"), n("Existencia"), n("Precio 1"),
                    n("Precio 2"), n("Precio 3")), -1, null);

    public static final Vista CLIENTES = new Vista("Clientes", "Reporte de clientes",
            "SELECT nombre, dui, nit, nrc, telefono, distrito, compras, total, ultima FROM reporteclientes(?::date, ?::date)",
            Reportes::periodo, true, false, false, false, true,
            List.of(t("Cliente"), t("DUI"), t("NIT"), t("NRC"), t("Teléfonos"), t("Distrito / municipio"),
                    e("Compras", true), s("Total comprado"), fh("Última compra")), -1, null);

    public static final Vista PROVEEDORES = new Vista("Proveedores", "Reporte de proveedores",
            "SELECT nombre, representante, nit, telefono, email, compras, total, ultima FROM reporteproveedores(?::date, ?::date)",
            Reportes::periodo, true, false, false, false, true,
            List.of(t("Proveedor"), t("Representante"), t("NIT"), t("Teléfonos"), t("Correo"), e("Compras", true),
                    s("Total comprado"), fh("Última compra")), -1, null);
}
