package configuracion;

/**
 * Configuración propia de cada equipo (Terminal.properties, en la carpeta de datos, ver Carpeta):
 * la caja que usa este equipo y sus impresoras. No se comparte entre equipos.
 */
public final class Terminal {

    private static final String ARCHIVO = "Terminal";

    private Terminal() {
    }

    private static String leer(String clave, String porDefecto) {
        if (!java.nio.file.Files.exists(Carpeta.archivo(ARCHIVO + ".properties"))) {
            return porDefecto;
        }
        String valor = new Gestionar().Leer(ARCHIVO, clave);
        return valor == null || valor.isBlank() ? porDefecto : valor.trim();
    }

    private static void guardar(String clave, String valor) {
        new Gestionar().Modificar(ARCHIVO, clave, valor == null ? "" : valor);
    }

    /** Caja (tabla cajas) en la que vende este equipo. */
    public static int getCaja() {
        try {
            return Integer.parseInt(leer("caja", "1"));
        } catch (NumberFormatException ex) {
            return 1;
        }
    }

    public static void setCaja(int caja) {
        guardar("caja", String.valueOf(caja));
    }

    /** Impresora de tickets y cortes de caja (vacío = impresora predeterminada del sistema). */
    public static String getImpresoraTickets() {
        return leer("impresora.tickets", "");
    }

    public static void setImpresoraTickets(String nombre) {
        guardar("impresora.tickets", nombre);
    }

    /** Impresora de facturas y comprobantes de crédito fiscal (hoja carta). */
    public static String getImpresoraDocumentos() {
        return leer("impresora.documentos", "");
    }

    public static void setImpresoraDocumentos(String nombre) {
        guardar("impresora.documentos", nombre);
    }

    /** Ancho del papel de la impresora de tickets en milímetros (58 u 80). */
    public static int getAnchoTicket() {
        return "58".equals(leer("ticket.ancho", "80")) ? 58 : 80;
    }

    public static void setAnchoTicket(int mm) {
        guardar("ticket.ancho", String.valueOf(mm == 58 ? 58 : 80));
    }

    /** Si es verdadero se imprime al registrar la venta; si no, se muestra la vista previa. */
    public static boolean isImprimirAlVender() {
        return Boolean.parseBoolean(leer("imprimir.automatico", "false"));
    }

    public static void setImprimirAlVender(boolean valor) {
        guardar("imprimir.automatico", String.valueOf(valor));
    }

    /** Carpeta de los respaldos de la base de datos (vacío = Respaldos en la carpeta de datos). */
    public static String getCarpetaRespaldos() {
        return leer("respaldo.carpeta", "");
    }

    public static void setCarpetaRespaldos(String carpeta) {
        guardar("respaldo.carpeta", carpeta);
    }

    /** Respaldo automático diario de la base de datos desde este equipo. */
    public static boolean isRespaldoAutomatico() {
        return Boolean.parseBoolean(leer("respaldo.automatico", "false"));
    }

    public static void setRespaldoAutomatico(boolean valor) {
        guardar("respaldo.automatico", String.valueOf(valor));
    }

    /** Cuántos respaldos automáticos se conservan (los más viejos se borran). */
    public static int getRespaldosConservar() {
        try {
            return Math.max(1, Integer.parseInt(leer("respaldo.conservar", "10").trim()));
        } catch (NumberFormatException ex) {
            return 10;
        }
    }

    public static void setRespaldosConservar(int cantidad) {
        guardar("respaldo.conservar", String.valueOf(Math.max(1, cantidad)));
    }

    /** Resultado del último respaldo automático (para mostrarlo en la pantalla de respaldo). */
    public static String getUltimoRespaldoAutomatico() {
        return leer("respaldo.ultimo", "");
    }

    public static void setUltimoRespaldoAutomatico(String texto) {
        guardar("respaldo.ultimo", texto);
    }
}
