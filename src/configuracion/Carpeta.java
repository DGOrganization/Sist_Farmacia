package configuracion;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Carpeta donde la aplicación guarda sus archivos (Empresa.properties, Terminal.properties,
 * sistfarmacia.properties, imágenes de productos y respaldos).
 *
 * Orden:
 *   1. -Dfarmacia.datos=/ruta
 *   2. La carpeta de ejecución, si ya tiene Empresa.properties y se puede escribir en ella
 *      (instalaciones anteriores y desarrollo: todo sigue donde estaba).
 *   3. ~/.sist-farmacia (instalación con el instalador de Windows: Archivos de programa no se
 *      puede modificar sin permisos de administrador).
 * Si un archivo no existe en la carpeta de datos y viene con la aplicación (plantilla junto al
 * .jar), se copia la primera vez.
 */
public final class Carpeta {

    private static Path datos;

    private Carpeta() {
    }

    public static synchronized Path datos() {
        if (datos == null) {
            datos = elegir();
            try {
                Files.createDirectories(datos);
            } catch (IOException ex) {
                System.err.println("No se pudo crear " + datos + ": " + ex.getMessage());
            }
        }
        return datos;
    }

    private static Path elegir() {
        String explicita = System.getProperty("farmacia.datos");
        if (explicita != null && !explicita.isBlank()) {
            return Path.of(explicita).toAbsolutePath();
        }
        Path actual = Path.of("").toAbsolutePath();
        if (Files.isRegularFile(actual.resolve("Empresa.properties")) && Files.isWritable(actual)) {
            return actual;
        }
        return Path.of(System.getProperty("user.home"), ".sist-farmacia");
    }

    /** Archivo dentro de la carpeta de datos; si falta y la aplicación trae una plantilla, se copia. */
    public static Path archivo(String nombre) {
        Path destino = datos().resolve(nombre);
        if (!Files.exists(destino)) {
            Path app = aplicacion();
            Path plantilla = app == null ? null : app.resolve(nombre);
            if (plantilla != null && Files.isRegularFile(plantilla) && !plantilla.equals(destino)) {
                try {
                    Files.copy(plantilla, destino, StandardCopyOption.COPY_ATTRIBUTES);
                } catch (IOException ex) {
                    System.err.println("No se pudo copiar " + plantilla + ": " + ex.getMessage());
                }
            }
        }
        return destino;
    }

    /** Subcarpeta de datos (se crea si no existe). */
    public static Path subcarpeta(String... partes) {
        Path p = datos();
        for (String parte : partes) {
            p = p.resolve(parte);
        }
        try {
            Files.createDirectories(p);
        } catch (IOException ex) {
            System.err.println("No se pudo crear " + p + ": " + ex.getMessage());
        }
        return p;
    }

    public static Path productos() {
        return subcarpeta("Recursos", "Productos");
    }

    public static Path respaldos() {
        return subcarpeta("Respaldos");
    }

    /** Carpeta donde está el .jar de la aplicación (o null si no se puede saber). */
    public static Path aplicacion() {
        try {
            Path jar = Path.of(Carpeta.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            return Files.isDirectory(jar) ? jar : jar.getParent();
        } catch (URISyntaxException | RuntimeException ex) {
            return null;
        }
    }
}
