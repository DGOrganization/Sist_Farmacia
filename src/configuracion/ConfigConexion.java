package configuracion;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Configuración de la aplicación leída fuera del código fuente.
 *
 * Orden de búsqueda del archivo (el primero que exista):
 *   1. Ruta indicada con -Dfarmacia.config=/ruta/sistfarmacia.properties
 *   2. ./sistfarmacia.properties (carpeta desde donde se ejecuta)
 *   3. Carpeta de datos de la aplicación (ver Carpeta)
 *   4. ~/.sist-farmacia/sistfarmacia.properties
 * El asistente de base de datos (Configuración > Base de Datos) lo crea o modifica.
 *
 * Las variables de entorno tienen prioridad sobre el archivo:
 *   FARMACIA_DB_URL, FARMACIA_DB_USER, FARMACIA_DB_PASSWORD, FARMACIA_TEMA
 *
 * Antes (2017) la URL, el usuario y la contraseña de PostgreSQL estaban escritos en Conexion.java.
 */
public final class ConfigConexion {

    public static final String ARCHIVO = "sistfarmacia.properties";

    private static Properties PROPS = cargar();

    private ConfigConexion() {
    }

    public static String url() {
        return valor("FARMACIA_DB_URL", "db.url", "jdbc:postgresql://localhost:5432/db_farmacia");
    }

    public static String usuario() {
        return valor("FARMACIA_DB_USER", "db.usuario", "postgres");
    }

    public static String clave() {
        return valor("FARMACIA_DB_PASSWORD", "db.clave", "");
    }

    /** "claro" (por defecto) u "oscuro". */
    public static String tema() {
        return valor("FARMACIA_TEMA", "apariencia.tema", "claro");
    }

    /** Ruta del archivo de configuración en uso, o null si no se encontró ninguno. */
    public static Path archivoEnUso() {
        return ubicar();
    }

    /** Propiedad del archivo (sin variables de entorno), por ejemplo respaldo.pgbin. */
    public static String propiedad(String nombre, String porDefecto) {
        String v = PROPS.getProperty(nombre);
        return v != null && !v.isBlank() ? v.trim() : porDefecto;
    }

    /** True si la conexión viene de variables de entorno (el archivo no se usa para ella). */
    public static boolean usaVariablesDeEntorno() {
        String env = System.getenv("FARMACIA_DB_URL");
        return env != null && !env.isBlank();
    }

    /**
     * Guarda los valores en el archivo en uso (o crea uno en la carpeta de datos), conservando
     * las demás propiedades, y los vuelve a leer.
     */
    public static synchronized Path guardar(java.util.Map<String, String> valores) throws IOException {
        Path archivo = ubicar();
        if (archivo == null || !Files.isWritable(archivo)) {
            archivo = Carpeta.datos().resolve(ARCHIVO);
        }
        Properties p = new Properties();
        if (Files.isRegularFile(archivo)) {
            try (InputStream in = Files.newInputStream(archivo)) {
                p.load(in);
            }
        }
        valores.forEach((k, v) -> {
            if (v == null) {
                p.remove(k);
            } else {
                p.setProperty(k, v);
            }
        });
        try (java.io.OutputStream out = Files.newOutputStream(archivo)) {
            p.store(out, "Sistema de Farmacia - conexion a PostgreSQL");
        }
        PROPS = cargar();
        return archivo;
    }

    private static String valor(String variableEntorno, String propiedad, String porDefecto) {
        String env = System.getenv(variableEntorno);
        if (env != null && !env.isBlank()) {
            return env.trim();
        }
        String prop = PROPS.getProperty(propiedad);
        return prop != null && !prop.isBlank() ? prop.trim() : porDefecto;
    }

    private static Path ubicar() {
        String explicita = System.getProperty("farmacia.config");
        Path[] candidatos = {
            explicita != null ? Path.of(explicita) : null,
            Path.of(ARCHIVO),
            Carpeta.datos().resolve(ARCHIVO),
            Path.of(System.getProperty("user.home"), ".sist-farmacia", ARCHIVO)
        };
        for (Path p : candidatos) {
            if (p != null && Files.isRegularFile(p)) {
                return p;
            }
        }
        return null;
    }

    private static Properties cargar() {
        Properties p = new Properties();
        Path archivo = ubicar();
        if (archivo != null) {
            try (InputStream in = Files.newInputStream(archivo)) {
                p.load(in);
            } catch (IOException ex) {
                System.err.println("No se pudo leer " + archivo + ": " + ex.getMessage());
            }
        }
        return p;
    }
}
