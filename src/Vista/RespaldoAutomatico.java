package Vista;

import configuracion.ConfigConexion;
import configuracion.Terminal;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Stream;
import modelo.BaseDatos;

/**
 * Respaldo automático diario (Configuración &gt; Respaldo de Datos): al iniciar sesión y luego cada
 * hora revisa si ya hay un respaldo automático de hoy; si no, lo crea en segundo plano y borra los
 * automáticos más viejos, dejando los últimos N. Los respaldos manuales no se borran nunca.
 */
public final class RespaldoAutomatico {

    public static final String PREFIJO = "auto_";
    private static final Logger LOG = Logger.getLogger(RespaldoAutomatico.class.getName());
    private static final AtomicBoolean EN_CURSO = new AtomicBoolean();
    private static javax.swing.Timer temporizador;

    private RespaldoAutomatico() {
    }

    /** Programa la revisión: un minuto después de iniciar sesión y luego cada hora. */
    public static synchronized void iniciar() {
        if (temporizador != null) {
            return;
        }
        temporizador = new javax.swing.Timer(60 * 60 * 1000, e -> revisarEnSegundoPlano());
        temporizador.setInitialDelay(60 * 1000);
        temporizador.start();
    }

    public static void revisarEnSegundoPlano() {
        if (!Terminal.isRespaldoAutomatico()) {
            return;
        }
        Thread t = new Thread(() -> {
            try {
                revisar(BaseDatos.buscarHerramientas());
            } catch (Exception ex) {
                LOG.log(Level.WARNING, "Respaldo automático", ex);
            }
        }, "respaldo-automatico");
        t.setDaemon(true);
        t.start();
    }

    /**
     * Crea el respaldo de hoy si falta y aplica el límite de copias. Devuelve el archivo creado o
     * null si no hacía falta (o si está desactivado). El resultado queda en Terminal.properties.
     */
    public static Path revisar(BaseDatos.Herramientas h) throws IOException {
        if (!Terminal.isRespaldoAutomatico() || !EN_CURSO.compareAndSet(false, true)) {
            return null;
        }
        try {
            Path carpeta = frmRespaldo.carpeta();
            String base = BaseDatos.actual().base();
            String hoy = PREFIJO + base + "_" + LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE);
            boolean hayDeHoy;
            try (Stream<Path> s = Files.list(carpeta)) {
                hayDeHoy = s.anyMatch(p -> p.getFileName().toString().startsWith(hoy) && p.toString().endsWith(".backup"));
            }
            Path creado = null;
            if (!hayDeHoy) {
                if (h == null) {
                    throw new IOException("No se encontró pg_dump para el respaldo automático");
                }
                Path destino = carpeta.resolve(frmRespaldo.nombre(PREFIJO + base));
                try {
                    BaseDatos.respaldar(h, BaseDatos.actual(), ConfigConexion.usuario(), ConfigConexion.clave(), destino, s -> { });
                } catch (IOException ex) {
                    Terminal.setUltimoRespaldoAutomatico("Error " + ahora() + ": " + ex.getMessage());
                    throw ex;
                }
                creado = destino;
                Terminal.setUltimoRespaldoAutomatico("Correcto " + ahora() + ": " + destino.getFileName());
            }
            depurar(carpeta, Terminal.getRespaldosConservar());
            return creado;
        } finally {
            EN_CURSO.set(false);
        }
    }

    /** Borra los respaldos automáticos más viejos y deja los últimos {@code conservar}. */
    public static List<Path> depurar(Path carpeta, int conservar) throws IOException {
        List<Path> automaticos;
        try (Stream<Path> s = Files.list(carpeta)) {
            automaticos = s.filter(p -> p.getFileName().toString().startsWith(PREFIJO)
                    && p.getFileName().toString().endsWith(".backup"))
                    .sorted(Comparator.comparing((Path p) -> p.getFileName().toString()).reversed())
                    .toList();
        }
        List<Path> borrados = new ArrayList<>();
        for (int i = Math.max(1, conservar); i < automaticos.size(); i++) {
            Files.deleteIfExists(automaticos.get(i));
            borrados.add(automaticos.get(i));
        }
        return borrados;
    }

    private static String ahora() {
        return LocalDateTime.now().format(Ui.FECHA_HORA);
    }
}
