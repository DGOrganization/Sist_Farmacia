package impresion;

import configuracion.Carpeta;
import configuracion.Gestionar;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import javax.imageio.ImageIO;

/**
 * Logo de la empresa (Configuración > Datos de Empresa). Se guarda una copia en la carpeta de
 * datos como logo.png y su nombre en Empresa.properties (clave "logo").
 */
public final class Logo {

    private static Path cargado;
    private static long modificado;
    private static BufferedImage imagen;

    private Logo() {
    }

    /** Archivo del logo o null si no hay. */
    public static Path archivo() {
        String nombre = new Gestionar().Leer("Empresa", "logo");
        if (nombre == null || nombre.isBlank()) {
            return null;
        }
        Path p = Carpeta.datos().resolve(nombre.trim());
        return Files.isRegularFile(p) ? p : null;
    }

    /** Imagen del logo (se relee si el archivo cambió) o null. */
    public static synchronized BufferedImage imagen() {
        Path p = archivo();
        if (p == null) {
            return null;
        }
        try {
            long mod = Files.getLastModifiedTime(p).toMillis();
            if (!p.equals(cargado) || mod != modificado) {
                imagen = ImageIO.read(p.toFile());
                cargado = p;
                modificado = mod;
            }
            return imagen;
        } catch (IOException ex) {
            return null;
        }
    }

    /** Copia la imagen elegida como logo.png en la carpeta de datos y la registra. */
    public static void guardar(Path origen) throws IOException {
        BufferedImage img = ImageIO.read(origen.toFile());
        if (img == null) {
            throw new IOException("El archivo no es una imagen PNG, JPG, GIF o BMP");
        }
        Path destino = Carpeta.datos().resolve("logo.png");
        Path temporal = Carpeta.datos().resolve("logo.png.tmp");
        ImageIO.write(img, "png", temporal.toFile());
        Files.move(temporal, destino, StandardCopyOption.REPLACE_EXISTING);
        new Gestionar().Modificar("Empresa", "logo", "logo.png");
    }

    /** Quita el logo (borra la copia). */
    public static void quitar() throws IOException {
        Path p = archivo();
        new Gestionar().Modificar("Empresa", "logo", "");
        if (p != null) {
            Files.deleteIfExists(p);
        }
    }
}
