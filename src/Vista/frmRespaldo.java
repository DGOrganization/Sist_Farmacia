package Vista;

import configuracion.Carpeta;
import configuracion.ConfigConexion;
import configuracion.Terminal;
import java.awt.BorderLayout;
import java.awt.Cursor;
import java.awt.GridLayout;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.stream.Stream;
import javax.swing.BorderFactory;
import javax.swing.JFileChooser;
import javax.swing.JInternalFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SwingWorker;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.DefaultTableModel;
import modelo.BaseDatos;
import modelo.Conexion;

/**
 * Configuración > Respaldo de Datos: crea respaldos completos de la base (pg_dump) en la carpeta
 * de respaldos y restaura uno de ellos (con un respaldo automático previo).
 */
public class frmRespaldo extends JInternalFrame {

    final JLabel lblHerramienta = new JLabel("Buscando pg_dump…");
    final JLabel lblCarpeta = new JLabel();
    final JLabel lblEstado = new JLabel(" ");
    final JTable tabla = Ui.tabla(new String[]{"Archivo", "Fecha", "Tamaño (MB)"},
            new Class<?>[]{String.class, LocalDateTime.class, BigDecimal.class});
    private BaseDatos.Herramientas herramientas;
    private boolean ocupado;

    public frmRespaldo() {
        super("Respaldo de datos", true, true, true, true);
        setFrameIcon(new javax.swing.ImageIcon(getClass().getResource("/Iconos/save24.png")));
        tabla.setName("tabla");
        lblEstado.setName("lblEstado");
        lblHerramienta.setName("lblHerramienta");
        BaseDatos.Destino d = BaseDatos.actual();
        JPanel info = new JPanel(new GridLayout(0, 1));
        info.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
        info.add(new JLabel("Base de datos: " + d.base() + " en " + d.servidor() + ":" + d.puerto()));
        info.add(lblHerramienta);
        info.add(lblCarpeta);
        info.add(panelAutomatico());
        JPanel arriba = new JPanel(new BorderLayout());
        arriba.add(info, BorderLayout.CENTER);
        arriba.add(Ui.fila(Ui.boton("Crear respaldo ahora", "save24.png", e -> respaldar()),
                Ui.boton("Restaurar…", "back24.png", e -> restaurar()),
                Ui.boton("Cambiar carpeta…", "open24.png", e -> cambiarCarpeta()),
                Ui.boton("Actualizar", "refresh16.png", e -> listar())), BorderLayout.SOUTH);
        add(arriba, BorderLayout.NORTH);
        add(new JScrollPane(tabla), BorderLayout.CENTER);
        lblEstado.setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));
        add(lblEstado, BorderLayout.SOUTH);
        tabla.getColumnModel().getColumn(0).setPreferredWidth(360);
        Ui.modelo(tabla).setRowCount(0);
        tabla.getRowSorter().toggleSortOrder(1);
        tabla.getRowSorter().toggleSortOrder(1);
        setSize(900, 520);
        listar();
        new SwingWorker<BaseDatos.Herramientas, Void>() {
            @Override
            protected BaseDatos.Herramientas doInBackground() {
                return BaseDatos.buscarHerramientas();
            }

            @Override
            protected void done() {
                try {
                    herramientas = get();
                } catch (Exception ex) {
                    herramientas = null;
                }
                lblHerramienta.setText(herramientas == null
                        ? "No se encontró pg_dump: instale PostgreSQL en este equipo o indique su carpeta bin en "
                        + "sistfarmacia.properties (respaldo.pgbin=C:\\\\Program Files\\\\PostgreSQL\\\\16\\\\bin)"
                        : "Herramienta: " + herramientas.descripcion());
            }
        }.execute();
    }

    final javax.swing.JCheckBox chkAutomatico = new javax.swing.JCheckBox("Respaldo automático diario");
    final javax.swing.JSpinner spConservar = new javax.swing.JSpinner(new javax.swing.SpinnerNumberModel(10, 1, 365, 1));
    final JLabel lblAutomatico = new JLabel();

    /** Opciones del respaldo automático (se guardan en Terminal.properties de este equipo). */
    private JPanel panelAutomatico() {
        chkAutomatico.setName("chkAutomatico");
        spConservar.setName("spConservar");
        lblAutomatico.setName("lblAutomatico");
        chkAutomatico.setSelected(Terminal.isRespaldoAutomatico());
        chkAutomatico.setToolTipText("Al iniciar sesión y cada hora: si todavía no hay respaldo de hoy, se crea en segundo plano");
        spConservar.setValue(Terminal.getRespaldosConservar());
        mostrarUltimoAutomatico();
        chkAutomatico.addActionListener(e -> {
            Terminal.setRespaldoAutomatico(chkAutomatico.isSelected());
            if (chkAutomatico.isSelected()) {
                RespaldoAutomatico.iniciar();
                RespaldoAutomatico.revisarEnSegundoPlano();
                lblAutomatico.setText("Se creará el respaldo de hoy en segundo plano si todavía no existe.");
            } else {
                mostrarUltimoAutomatico();
            }
        });
        spConservar.addChangeListener(e -> Terminal.setRespaldosConservar((Integer) spConservar.getValue()));
        JPanel p = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 0, 0));
        p.add(chkAutomatico);
        p.add(new JLabel("   Conservar los últimos "));
        p.add(spConservar);
        p.add(new JLabel(" respaldos automáticos (los manuales no se borran)   "));
        p.add(lblAutomatico);
        return p;
    }

    private void mostrarUltimoAutomatico() {
        String u = Terminal.getUltimoRespaldoAutomatico();
        lblAutomatico.setText(u.isBlank() ? "" : "Último: " + u);
    }

    static Path carpeta() {
        String c = Terminal.getCarpetaRespaldos();
        if (c != null && !c.isBlank()) {
            Path p = Path.of(c);
            try {
                Files.createDirectories(p);
                return p;
            } catch (IOException ex) {
                // se usa la carpeta por defecto
            }
        }
        return Carpeta.respaldos();
    }

    void listar() {
        Path dir = carpeta();
        lblCarpeta.setText("Carpeta de respaldos: " + dir.toAbsolutePath());
        DefaultTableModel m = Ui.modelo(tabla);
        m.setRowCount(0);
        try (Stream<Path> s = Files.list(dir)) {
            s.filter(p -> p.getFileName().toString().endsWith(".backup")).forEach(p -> {
                try {
                    m.addRow(new Object[]{p.getFileName().toString(),
                        LocalDateTime.ofInstant(Files.getLastModifiedTime(p).toInstant(), ZoneId.systemDefault()),
                        BigDecimal.valueOf(Files.size(p)).divide(BigDecimal.valueOf(1024 * 1024), 2, RoundingMode.HALF_UP)});
                } catch (IOException ex) {
                    // archivo borrado mientras se listaba
                }
            });
        } catch (IOException ex) {
            lblEstado.setText("No se pudo leer la carpeta: " + ex.getMessage());
        }
    }

    private boolean listo() {
        if (ocupado) {
            return false;
        }
        if (herramientas == null) {
            JOptionPane.showMessageDialog(this, lblHerramienta.getText(), Ui.titulo(), JOptionPane.WARNING_MESSAGE);
            return false;
        }
        return true;
    }

    static String nombre(String prefijo) {
        return prefijo + "_" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")) + ".backup";
    }

    private void enSegundoPlano(String mensaje, Runnable tarea, Runnable alTerminar) {
        ocupado = true;
        lblEstado.setText(mensaje);
        setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() {
                tarea.run();
                return null;
            }

            @Override
            protected void done() {
                ocupado = false;
                setCursor(Cursor.getDefaultCursor());
                listar();
                alTerminar.run();
            }
        }.execute();
    }

    void respaldar() {
        if (!listo()) {
            return;
        }
        Path archivo = carpeta().resolve(nombre(BaseDatos.actual().base()));
        String[] error = {null};
        enSegundoPlano("Creando respaldo…", () -> {
            try {
                BaseDatos.respaldar(herramientas, BaseDatos.actual(), ConfigConexion.usuario(), ConfigConexion.clave(), archivo, s -> { });
            } catch (IOException ex) {
                error[0] = ex.getMessage();
            }
        }, () -> {
            if (error[0] == null) {
                lblEstado.setText("Respaldo creado: " + archivo.getFileName());
                JOptionPane.showMessageDialog(this, "Respaldo creado:\n" + archivo, Ui.titulo(), JOptionPane.INFORMATION_MESSAGE);
            } else {
                lblEstado.setText("Error al crear el respaldo");
                JOptionPane.showMessageDialog(this, "No se pudo crear el respaldo:\n" + error[0], Ui.titulo(), JOptionPane.ERROR_MESSAGE);
            }
        });
    }

    void restaurar() {
        if (!listo()) {
            return;
        }
        Path archivo;
        int fila = Ui.seleccion(tabla);
        if (fila >= 0) {
            archivo = carpeta().resolve((String) Ui.modelo(tabla).getValueAt(fila, 0));
        } else {
            JFileChooser fc = new JFileChooser(carpeta().toFile());
            fc.setFileFilter(new FileNameExtensionFilter("Respaldo de PostgreSQL (*.backup)", "backup"));
            if (fc.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) {
                return;
            }
            archivo = fc.getSelectedFile().toPath();
        }
        JTextField admin = new JTextField("postgres", 14);
        JPasswordField clave = new JPasswordField(14);
        JTextField confirmar = new JTextField(10);
        admin.setName("txtAdmin");
        clave.setName("txtClaveAdmin");
        confirmar.setName("txtConfirmar");
        JPanel p = new JPanel(new GridLayout(0, 1, 4, 4));
        p.add(new JLabel("<html>Se reemplazarán <b>todos</b> los datos actuales por los del respaldo<br>" + archivo.getFileName()
                + "<br>Antes se guardará automáticamente un respaldo de los datos actuales.<br>"
                + "Los demás equipos deben cerrar la aplicación mientras tanto.</html>"));
        p.add(new JLabel("Usuario administrador de PostgreSQL:"));
        p.add(admin);
        p.add(new JLabel("Contraseña:"));
        p.add(clave);
        p.add(new JLabel("Escriba RESTAURAR para confirmar:"));
        p.add(confirmar);
        if (JOptionPane.showConfirmDialog(this, p, "Restaurar respaldo", JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.WARNING_MESSAGE) != JOptionPane.OK_OPTION) {
            return;
        }
        if (!"RESTAURAR".equals(confirmar.getText().trim().toUpperCase())) {
            JOptionPane.showMessageDialog(this, "No se escribió RESTAURAR: no se cambió nada", Ui.titulo(), JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        Path previo = carpeta().resolve(nombre("antes_de_restaurar"));
        String[] error = {null};
        enSegundoPlano("Restaurando… no cierre la aplicación", () -> {
            try {
                BaseDatos.respaldar(herramientas, BaseDatos.actual(), ConfigConexion.usuario(), ConfigConexion.clave(), previo, s -> { });
                Conexion.reiniciar(); // libera las conexiones de esta aplicación
                BaseDatos.restaurar(herramientas, BaseDatos.actual(), admin.getText().trim(), new String(clave.getPassword()),
                        archivo, ConfigConexion.usuario(), s -> { });
                Conexion.reiniciar();
            } catch (IOException | java.sql.SQLException ex) {
                error[0] = ex.getMessage();
            }
        }, () -> {
            if (error[0] == null) {
                lblEstado.setText("Restaurado desde " + archivo.getFileName());
                JOptionPane.showMessageDialog(this, "Datos restaurados desde\n" + archivo.getFileName()
                        + "\n\nLos datos anteriores quedaron en " + previo.getFileName()
                        + "\nCierre y vuelva a abrir las demás ventanas para ver los datos restaurados.",
                        Ui.titulo(), JOptionPane.INFORMATION_MESSAGE);
            } else {
                lblEstado.setText("Error al restaurar: la base quedó como estaba");
                JOptionPane.showMessageDialog(this, "No se pudo restaurar (la base quedó como estaba):\n" + error[0],
                        Ui.titulo(), JOptionPane.ERROR_MESSAGE);
            }
        });
    }

    void cambiarCarpeta() {
        JFileChooser fc = new JFileChooser(carpeta().toFile());
        fc.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        fc.setDialogTitle("Carpeta para los respaldos (por ejemplo, una memoria USB o una carpeta sincronizada)");
        if (fc.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            Terminal.setCarpetaRespaldos(fc.getSelectedFile().getAbsolutePath());
            listar();
        }
    }
}
