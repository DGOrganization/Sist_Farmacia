package Vista;

import configuracion.ConfigConexion;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Window;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import modelo.BaseDatos;
import modelo.BaseDatos.Destino;
import modelo.Conexion;
import modelo.Errores;

/**
 * Configuración > Base de Datos (y desde el inicio de sesión si no hay conexión):
 * configura la conexión de la aplicación, crea una base nueva con todos los scripts, o
 * actualiza una existente, sin usar psql ni la línea de comandos.
 */
public class frmBaseDatos extends JDialog {

    final JTextField txtServidor = new JTextField(14);
    final JTextField txtPuerto = new JTextField(5);
    final JTextField txtBase = new JTextField(14);
    final JTextField txtUsuario = new JTextField(14);
    final JPasswordField txtClave = new JPasswordField(14);
    final JTextField txtAdmin = new JTextField("postgres", 14);
    final JPasswordField txtClaveAdmin = new JPasswordField(14);
    final JPasswordField txtClaveSistema = new JPasswordField(14);
    final JTextArea log = new JTextArea(10, 60);
    final JLabel lblArchivo = new JLabel();
    private final JPanel botones = new JPanel();
    private boolean ocupado;

    public frmBaseDatos(Window padre) {
        super(padre, "Base de datos", ModalityType.APPLICATION_MODAL);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        txtServidor.setName("txtServidor");
        txtPuerto.setName("txtPuerto");
        txtBase.setName("txtBase");
        txtUsuario.setName("txtUsuario");
        txtClave.setName("txtClave");
        txtAdmin.setName("txtAdmin");
        txtClaveAdmin.setName("txtClaveAdmin");
        txtClaveSistema.setName("txtClaveSistema");
        log.setName("log");
        log.setEditable(false);
        log.setLineWrap(true);
        log.setWrapStyleWord(true);

        Destino d = BaseDatos.actual();
        txtServidor.setText(d.servidor());
        txtPuerto.setText(String.valueOf(d.puerto()));
        txtBase.setText(d.base());
        txtUsuario.setText(ConfigConexion.usuario());
        txtClave.setText(ConfigConexion.clave());
        java.nio.file.Path archivo = ConfigConexion.archivoEnUso();
        lblArchivo.setText(archivo == null ? "Todavía no hay archivo de configuración: se creará al guardar."
                : "Archivo: " + archivo.toAbsolutePath());

        JPanel conexion = new JPanel(new GridBagLayout());
        conexion.setBorder(BorderFactory.createTitledBorder("1. Conexión de la aplicación"));
        int y = 0;
        y = campo(conexion, y, "Servidor:", txtServidor, "Puerto:", txtPuerto);
        y = campo(conexion, y, "Base de datos:", txtBase, null, null);
        y = campo(conexion, y, "Usuario:", txtUsuario, "Contraseña:", txtClave);
        GridBagConstraints g = gbc(0, y);
        g.gridwidth = 4;
        conexion.add(lblArchivo, g);
        g = gbc(0, y + 1);
        g.gridwidth = 4;
        conexion.add(Ui.fila(Ui.boton("Probar conexión", "okay16.png", e -> probar()),
                Ui.boton("Guardar", "save24.png", e -> guardar(true))), g);
        if (ConfigConexion.usaVariablesDeEntorno()) {
            g = gbc(0, y + 2);
            g.gridwidth = 4;
            conexion.add(new JLabel("Aviso: la variable de entorno FARMACIA_DB_URL tiene prioridad sobre lo que se guarde aquí."), g);
        }

        JPanel admin = new JPanel(new GridBagLayout());
        admin.setBorder(BorderFactory.createTitledBorder("2. Instalar o actualizar (usuario administrador de PostgreSQL)"));
        y = campo(admin, 0, "Administrador:", txtAdmin, "Contraseña:", txtClaveAdmin);
        y = campo(admin, y, "Clave para el usuario darkps:", txtClaveSistema, null, null);
        g = gbc(0, y);
        g.gridwidth = 4;
        admin.add(new JLabel("<html>La clave de <b>darkps</b> (administrador del sistema) se usa solo al crear una base nueva."
                + "<br>Si el usuario de la aplicación no existe en PostgreSQL, se crea con la contraseña de arriba.</html>"), g);
        g = gbc(0, y + 1);
        g.gridwidth = 4;
        JButton crear = Ui.boton("Crear base de datos nueva", "add24.png", e -> crear());
        JButton actualizar = Ui.boton("Actualizar base existente", "refresh24.png", e -> actualizar());
        crear.setName("btnCrear");
        actualizar.setName("btnActualizar");
        admin.add(Ui.fila(crear, actualizar), g);

        JPanel arriba = new JPanel(new BorderLayout());
        arriba.add(conexion, BorderLayout.NORTH);
        arriba.add(admin, BorderLayout.CENTER);
        JPanel contenido = new JPanel(new BorderLayout(6, 6));
        contenido.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        contenido.add(arriba, BorderLayout.NORTH);
        contenido.add(new JScrollPane(log), BorderLayout.CENTER);
        botones.add(Ui.boton("Cerrar", "close16.png", e -> {
            if (!ocupado) {
                dispose();
            }
        }));
        contenido.add(botones, BorderLayout.SOUTH);
        setContentPane(contenido);
        pack();
        setLocationRelativeTo(padre);
    }

    /** Abre el asistente (modal). */
    public static void mostrar(Component padre) {
        Window w = padre == null ? null : SwingUtilities.getWindowAncestor(padre);
        if (padre instanceof Window pw) {
            w = pw;
        }
        new frmBaseDatos(w).setVisible(true);
    }

    private static GridBagConstraints gbc(int x, int y) {
        GridBagConstraints g = new GridBagConstraints();
        g.gridx = x;
        g.gridy = y;
        g.insets = new Insets(3, 4, 3, 4);
        g.anchor = GridBagConstraints.WEST;
        return g;
    }

    private static int campo(JPanel p, int y, String e1, Component c1, String e2, Component c2) {
        p.add(new JLabel(e1), gbc(0, y));
        p.add(c1, gbc(1, y));
        if (e2 != null) {
            p.add(new JLabel(e2), gbc(2, y));
            p.add(c2, gbc(3, y));
        }
        return y + 1;
    }

    private Destino destino() {
        int puerto;
        try {
            puerto = Integer.parseInt(txtPuerto.getText().trim());
        } catch (NumberFormatException ex) {
            puerto = 5432;
        }
        return new Destino(txtServidor.getText().trim(), puerto, txtBase.getText().trim());
    }

    private void escribir(String s) {
        SwingUtilities.invokeLater(() -> {
            log.append(s + "\n");
            log.setCaretPosition(log.getDocument().getLength());
        });
    }

    void probar() {
        try (Connection c = BaseDatos.conectar(destino().url(), txtUsuario.getText().trim(), new String(txtClave.getPassword()))) {
            Object v = modelo.Consulta.filas(c, "SELECT count(*) FROM pg_proc WHERE proname = 'obteneralertasinventario'").get(0)[0];
            boolean alDia = ((Number) v).intValue() > 0;
            escribir("Conexión correcta con " + destino().url()
                    + (alDia ? "" : "\nLa base no tiene las funciones de esta versión: use «Actualizar base existente»."));
            JOptionPane.showMessageDialog(this, "Conexión correcta" + (alDia ? "" : "\n\nLa base de datos necesita actualizarse."),
                    getTitle(), alDia ? JOptionPane.INFORMATION_MESSAGE : JOptionPane.WARNING_MESSAGE);
        } catch (SQLException ex) {
            escribir("Error de conexión: " + Errores.mensaje(ex));
            JOptionPane.showMessageDialog(this, "No se pudo conectar:\n" + Errores.mensaje(ex), getTitle(), JOptionPane.ERROR_MESSAGE);
        }
    }

    /** Guarda la conexión en sistfarmacia.properties y reinicia el pool de conexiones. */
    boolean guardar(boolean avisar) {
        Map<String, String> v = new LinkedHashMap<>();
        v.put("db.url", destino().url());
        v.put("db.usuario", txtUsuario.getText().trim());
        v.put("db.clave", new String(txtClave.getPassword()));
        try {
            java.nio.file.Path p = ConfigConexion.guardar(v);
            Conexion.reiniciar();
            lblArchivo.setText("Archivo: " + p.toAbsolutePath());
            escribir("Conexión guardada en " + p.toAbsolutePath());
            if (avisar) {
                JOptionPane.showMessageDialog(this, "Conexión guardada en\n" + p.toAbsolutePath(), getTitle(),
                        JOptionPane.INFORMATION_MESSAGE);
            }
            return true;
        } catch (java.io.IOException ex) {
            JOptionPane.showMessageDialog(this, "No se pudo guardar la configuración:\n" + ex.getMessage(), getTitle(),
                    JOptionPane.ERROR_MESSAGE);
            return false;
        }
    }

    private interface Tarea {
        String hacer() throws Exception;
    }

    private void enSegundoPlano(String titulo, Tarea tarea) {
        ocupado = true;
        setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        escribir("— " + titulo + " —");
        new SwingWorker<String, Void>() {
            @Override
            protected String doInBackground() throws Exception {
                return tarea.hacer();
            }

            @Override
            protected void done() {
                ocupado = false;
                setCursor(Cursor.getDefaultCursor());
                try {
                    String r = get();
                    escribir(r);
                    JOptionPane.showMessageDialog(frmBaseDatos.this, r, getTitle(), JOptionPane.INFORMATION_MESSAGE);
                } catch (Exception ex) {
                    Throwable c = ex.getCause() == null ? ex : ex.getCause();
                    String m = c instanceof SQLException s ? Errores.mensaje(s) : c.getMessage();
                    escribir("ERROR: " + m);
                    JOptionPane.showMessageDialog(frmBaseDatos.this, "No se pudo completar:\n" + m, getTitle(),
                            JOptionPane.ERROR_MESSAGE);
                }
            }
        }.execute();
    }

    private boolean faltaAdmin() {
        if (txtAdmin.getText().isBlank()) {
            JOptionPane.showMessageDialog(this, "Escriba el usuario administrador de PostgreSQL (normalmente postgres)",
                    getTitle(), JOptionPane.WARNING_MESSAGE);
            return true;
        }
        return false;
    }

    void crear() {
        if (faltaAdmin()) {
            return;
        }
        String claveSistema = new String(txtClaveSistema.getPassword());
        if (claveSistema.length() < 8) {
            JOptionPane.showMessageDialog(this, "Escriba una clave de al menos 8 caracteres para el usuario darkps",
                    getTitle(), JOptionPane.WARNING_MESSAGE);
            return;
        }
        Destino d = destino();
        String admin = txtAdmin.getText().trim(), claveAdmin = new String(txtClaveAdmin.getPassword());
        String app = txtUsuario.getText().trim(), claveApp = new String(txtClave.getPassword());
        if (JOptionPane.showConfirmDialog(this, "Se creará la base " + d.base() + " en " + d.servidor() + ":" + d.puerto()
                + " con los datos iniciales.\n¿Continuar?", getTitle(), JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
            return;
        }
        enSegundoPlano("Crear base de datos " + d.base(), () -> {
            try (Connection c = BaseDatos.conectar(d.url("postgres"), admin, claveAdmin)) {
                if (BaseDatos.existeBase(c, d.base())) {
                    throw new IllegalStateException("La base " + d.base() + " ya existe. Use «Actualizar base existente».");
                }
                boolean otroUsuario = !app.equalsIgnoreCase(admin);
                if (otroUsuario && !BaseDatos.existeRol(c, app)) {
                    if (claveApp.length() < 8) {
                        throw new IllegalStateException("Escriba en la sección 1 una contraseña de al menos 8 caracteres para "
                                + app + " (se creará en PostgreSQL)");
                    }
                    try (Statement st = c.createStatement()) {
                        st.execute("CREATE ROLE " + BaseDatos.identificador(app) + " LOGIN PASSWORD " + BaseDatos.literal(claveApp));
                    }
                    escribir("Usuario " + app + " creado en PostgreSQL");
                }
                try (Statement st = c.createStatement()) {
                    st.execute("CREATE DATABASE " + BaseDatos.identificador(d.base()) + " ENCODING 'UTF8' TEMPLATE template0");
                }
                escribir("Base " + d.base() + " creada");
            }
            try (Connection c = BaseDatos.conectar(d.url(), admin, claveAdmin)) {
                for (String s : BaseDatos.SCRIPTS_INSTALAR) {
                    BaseDatos.ejecutarScript(c, s, this::escribir);
                }
                modelo.Consulta.filas(c, "SELECT establecerclave('darkps', ?)", claveSistema);
                if (!app.equalsIgnoreCase(admin)) {
                    BaseDatos.darPermisos(c, d.base(), app);
                    escribir("Permisos asignados a " + app);
                }
            }
            SwingUtilities.invokeAndWait(() -> guardar(false));
            return "Base de datos " + d.base() + " instalada.\nInicie sesión con el usuario darkps y la clave que escribió.";
        });
    }

    void actualizar() {
        if (faltaAdmin()) {
            return;
        }
        Destino d = destino();
        String admin = txtAdmin.getText().trim(), claveAdmin = new String(txtClaveAdmin.getPassword());
        String app = txtUsuario.getText().trim();
        if (JOptionPane.showConfirmDialog(this, "Se actualizará la base " + d.base() + " a esta versión de la aplicación.\n"
                + "Los datos se conservan. Se recomienda crear antes un respaldo.\n¿Continuar?", getTitle(),
                JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
            return;
        }
        enSegundoPlano("Actualizar base de datos " + d.base(), () -> {
            try (Connection c = BaseDatos.conectar(d.url(), admin, claveAdmin)) {
                for (String s : BaseDatos.SCRIPTS_ACTUALIZAR) {
                    BaseDatos.ejecutarScript(c, s, this::escribir);
                }
                if (!app.equalsIgnoreCase(admin) && BaseDatos.existeRol(c, app)) {
                    BaseDatos.darPermisos(c, d.base(), app);
                    escribir("Permisos de " + app + " actualizados");
                }
            }
            return "Base de datos " + d.base() + " actualizada";
        });
    }
}
