package modelo;

import configuracion.ConfigConexion;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Instalación, actualización, respaldo y restauración de la base de datos desde la aplicación
 * (sin usar psql ni la línea de comandos).
 *
 * - Los scripts de instalación van dentro del .jar (carpeta sql/).
 * - Los respaldos usan pg_dump / pg_restore de PostgreSQL. Se buscan en: la propiedad
 *   respaldo.pgbin de sistfarmacia.properties, el PATH, C:\Program Files\PostgreSQL\*\bin y,
 *   si PostgreSQL corre en Docker, dentro del contenedor (respaldo.docker, "farmacia-db" por defecto).
 */
public final class BaseDatos {

    public static final String[] SCRIPTS_INSTALAR = {"bd_SistFarmaciaRespaldo.sql", "bd_SistFarmaciaFunciones.sql",
        "bd_SistFarmaciaMejoras.sql", "bd_SistFarmaciaDistritos.sql"};
    public static final String[] SCRIPTS_ACTUALIZAR = {"bd_SistFarmaciaMejoras.sql", "bd_SistFarmaciaDistritos.sql"};

    private BaseDatos() {
    }

    /** Servidor, puerto y base de una URL jdbc:postgresql://servidor:puerto/base?opciones. */
    public record Destino(String servidor, int puerto, String base) {

        public static Destino de(String url) {
            Matcher m = Pattern.compile("jdbc:postgresql://([^:/?]+)(?::(\\d+))?/([^?]+).*").matcher(url == null ? "" : url);
            if (!m.matches()) {
                return new Destino("localhost", 5432, "db_farmacia");
            }
            return new Destino(m.group(1), m.group(2) == null ? 5432 : Integer.parseInt(m.group(2)), m.group(3));
        }

        public String url() {
            return url(base);
        }

        public String url(String otraBase) {
            return "jdbc:postgresql://" + servidor + ":" + puerto + "/" + otraBase;
        }
    }

    public static Destino actual() {
        return Destino.de(ConfigConexion.url());
    }

    public static Connection conectar(String url, String usuario, String clave) throws SQLException {
        Properties p = new Properties();
        p.setProperty("user", usuario);
        p.setProperty("password", clave == null ? "" : clave);
        p.setProperty("ApplicationName", "SistFarmacia-Asistente");
        p.setProperty("connectTimeout", "8");
        DriverManager.setLoginTimeout(10);
        return DriverManager.getConnection(url, p);
    }

    /** Texto de un script incluido en la aplicación. */
    public static String script(String nombre) throws IOException {
        try (InputStream in = BaseDatos.class.getResourceAsStream("/sql/" + nombre)) {
            if (in != null) {
                return new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
        }
        // Desde el código fuente (desarrollo).
        Path p = Path.of("src", "modelo", nombre);
        if (Files.isRegularFile(p)) {
            return Files.readString(p, StandardCharsets.UTF_8);
        }
        throw new IOException("La aplicación no incluye el script " + nombre);
    }

    public static void ejecutarScript(Connection conn, String nombre, Consumer<String> log) throws IOException, SQLException {
        String sql = script(nombre);
        if (sql.startsWith("\uFEFF")) {
            sql = sql.substring(1);
        }
        if (nombre.contains("Respaldo")) {
            // El respaldo de 2017 asigna los objetos a "postgres": se asignan al administrador que instala.
            sql = sql.replace("OWNER TO postgres;", "OWNER TO CURRENT_USER;");
        }
        log.accept("Ejecutando " + nombre + "…");
        long t = System.currentTimeMillis();
        try (Statement st = conn.createStatement()) {
            st.execute(sql);
        }
        log.accept("  listo (" + (System.currentTimeMillis() - t) / 1000.0 + " s)");
    }

    public static boolean existeBase(Connection admin, String base) throws SQLException {
        return !Consulta.filas(admin, "SELECT 1 FROM pg_database WHERE datname = ?", base).isEmpty();
    }

    public static boolean existeRol(Connection admin, String rol) throws SQLException {
        return !Consulta.filas(admin, "SELECT 1 FROM pg_roles WHERE rolname = ?", rol).isEmpty();
    }

    public static String identificador(String s) {
        return "\"" + s.replace("\"", "\"\"") + "\"";
    }

    public static String literal(String s) {
        return "'" + s.replace("'", "''") + "'";
    }

    /** Permisos mínimos del usuario de la aplicación sobre la base (tablas, secuencias y funciones). */
    public static void darPermisos(Connection admin, String base, String rol) throws SQLException {
        try (Statement st = admin.createStatement()) {
            String r = identificador(rol);
            st.execute("GRANT CONNECT ON DATABASE " + identificador(base) + " TO " + r);
            st.execute("GRANT USAGE ON SCHEMA public TO " + r);
            st.execute("GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA public TO " + r);
            st.execute("GRANT USAGE, SELECT ON ALL SEQUENCES IN SCHEMA public TO " + r);
            st.execute("GRANT EXECUTE ON ALL FUNCTIONS IN SCHEMA public TO " + r);
        }
    }

    // ------------------------------------------------------------------ respaldos

    /** Forma de ejecutar pg_dump / pg_restore en este equipo, o null si no se encontró. */
    public record Herramientas(String descripcion, String bin, String contenedor) {

        List<String> comando(String herramienta, String clave) {
            List<String> c = new ArrayList<>();
            if (contenedor != null) {
                // "-e PGPASSWORD" sin valor: Docker toma la clave del entorno del proceso (no queda en la línea de comandos).
                c.addAll(List.of("docker", "exec", "-i", "-e", "PGPASSWORD", contenedor, herramienta));
            } else {
                String exe = herramienta + (esWindows() ? ".exe" : "");
                c.add(bin == null ? exe : Path.of(bin, exe).toString());
            }
            return c;
        }
    }

    static boolean esWindows() {
        return System.getProperty("os.name", "").toLowerCase().contains("win");
    }

    public static Herramientas buscarHerramientas() {
        String exe = "pg_dump" + (esWindows() ? ".exe" : "");
        String config = ConfigConexion.propiedad("respaldo.pgbin", null);
        if (config != null && Files.isRegularFile(Path.of(config, exe))) {
            return new Herramientas("pg_dump de " + config, config, null);
        }
        for (String dir : System.getenv().getOrDefault("PATH", "").split(File.pathSeparator)) {
            if (!dir.isBlank() && Files.isRegularFile(Path.of(dir, exe))) {
                return new Herramientas("pg_dump de " + dir, dir, null);
            }
        }
        if (esWindows()) {
            for (String raiz : new String[]{System.getenv("ProgramFiles"), "C:\\Program Files", "C:\\Program Files (x86)"}) {
                File[] versiones = raiz == null ? null : new File(raiz, "PostgreSQL").listFiles(File::isDirectory);
                if (versiones != null) {
                    File mejor = Arrays.stream(versiones).filter(v -> new File(v, "bin\\" + exe).isFile())
                            .max(Comparator.comparingDouble(v -> version(v.getName()))).orElse(null);
                    if (mejor != null) {
                        String bin = new File(mejor, "bin").getPath();
                        return new Herramientas("pg_dump de " + bin, bin, null);
                    }
                }
            }
        }
        String contenedor = ConfigConexion.propiedad("respaldo.docker", "farmacia-db");
        try {
            Process p = new ProcessBuilder("docker", "exec", contenedor, "pg_dump", "--version").redirectErrorStream(true).start();
            if (p.waitFor(15, TimeUnit.SECONDS) && p.exitValue() == 0) {
                return new Herramientas("pg_dump del contenedor Docker " + contenedor, null, contenedor);
            }
            p.destroyForcibly();
        } catch (IOException ex) {
            // Docker no está instalado
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
        return null;
    }

    private static double version(String s) {
        try {
            return Double.parseDouble(s.replaceAll("[^0-9.]", ""));
        } catch (NumberFormatException ex) {
            return 0;
        }
    }

    private static List<String> conexion(Herramientas h, Destino d, String usuario) {
        // Dentro del contenedor PostgreSQL escucha en su propio localhost:5432.
        return h.contenedor() != null
                ? List.of("-h", "localhost", "-p", "5432", "-U", usuario)
                : List.of("-h", d.servidor(), "-p", String.valueOf(d.puerto()), "-U", usuario);
    }

    /** Respaldo completo en formato personalizado de pg_dump (.backup). */
    public static void respaldar(Herramientas h, Destino d, String usuario, String clave, Path archivo, Consumer<String> log)
            throws IOException {
        List<String> cmd = new ArrayList<>(h.comando("pg_dump", clave));
        cmd.addAll(conexion(h, d, usuario));
        cmd.addAll(List.of("-Fc", "--no-password", d.base()));
        Path temporal = archivo.resolveSibling(archivo.getFileName() + ".parcial");
        ProcessBuilder pb = new ProcessBuilder(cmd).redirectOutput(temporal.toFile());
        pb.environment().put("PGPASSWORD", clave == null ? "" : clave);
        String error = ejecutar(pb, log);
        if (error != null) {
            Files.deleteIfExists(temporal);
            throw new IOException(error);
        }
        if (Files.size(temporal) == 0) {
            Files.deleteIfExists(temporal);
            throw new IOException("pg_dump no generó datos");
        }
        Files.move(temporal, archivo, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    }

    /**
     * Restaura un respaldo sobre la base actual: borra y vuelve a crear todos los objetos en una sola
     * transacción (si algo falla, la base queda como estaba). Requiere un usuario administrador.
     */
    public static void restaurar(Herramientas h, Destino d, String admin, String clave, Path archivo, String rolApp,
            Consumer<String> log) throws IOException, SQLException {
        List<String> cmd = new ArrayList<>(h.comando("pg_restore", clave));
        cmd.addAll(conexion(h, d, admin));
        cmd.addAll(List.of("--clean", "--if-exists", "--no-owner", "--no-privileges", "--single-transaction",
                "--no-password", "-d", d.base()));
        ProcessBuilder pb = new ProcessBuilder(cmd).redirectInput(archivo.toFile());
        pb.environment().put("PGPASSWORD", clave == null ? "" : clave);
        String error = ejecutar(pb, log);
        if (error != null) {
            throw new IOException(error);
        }
        if (rolApp != null && !rolApp.equalsIgnoreCase(admin)) {
            try (Connection c = conectar(d.url(), admin, clave)) {
                if (existeRol(c, rolApp)) {
                    darPermisos(c, d.base(), rolApp);
                    log.accept("Permisos de " + rolApp + " restablecidos");
                }
            }
        }
    }

    /** Ejecuta el proceso; devuelve null si terminó bien o el mensaje de error. */
    private static String ejecutar(ProcessBuilder pb, Consumer<String> log) throws IOException {
        Process p = pb.start();
        StringBuilder err = new StringBuilder();
        Thread lector = new Thread(() -> {
            try {
                err.append(new String(p.getErrorStream().readAllBytes(), StandardCharsets.UTF_8));
            } catch (IOException ex) {
                err.append(ex.getMessage());
            }
        });
        lector.start();
        try {
            if (!p.waitFor(30, TimeUnit.MINUTES)) {
                p.destroyForcibly();
                return "El proceso tardó demasiado y se canceló";
            }
            lector.join(5000);
        } catch (InterruptedException ex) {
            p.destroyForcibly();
            Thread.currentThread().interrupt();
            return "Cancelado";
        }
        String salida = err.toString().trim();
        if (!salida.isEmpty()) {
            log.accept(salida);
        }
        return p.exitValue() == 0 ? null : (salida.isEmpty() ? "Terminó con código " + p.exitValue() : salida);
    }
}
