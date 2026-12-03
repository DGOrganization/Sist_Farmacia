package Vista;

import configuracion.Terminal;
import impresion.Comprobantes;
import impresion.Documento;
import impresion.Impresora;
import impresion.VistaPrevia;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import javax.print.PrintService;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;

/**
 * Configurar Impresora: elige la impresora de tickets y la de documentos (factura
 * y crédito fiscal), el ancho del papel y si el ticket se imprime solo al vender.
 * Se guarda en Terminal.properties de este equipo.
 */
public class frmConfigImpresora extends JDialog {

    static final String PREDETERMINADA = "(Predeterminada de Windows)";
    private final JComboBox<String> cboTickets = new JComboBox<>();
    private final JComboBox<String> cboDocumentos = new JComboBox<>();
    private final JComboBox<String> cboAncho = new JComboBox<>(new String[]{"80 mm (42 caracteres)", "58 mm (32 caracteres)"});
    private final JCheckBox chkAutomatico = new JCheckBox("Imprimir el comprobante automáticamente al registrar cada venta");

    public frmConfigImpresora(java.awt.Frame padre) {
        super(padre, "Configurar Impresora", true);
        cboTickets.setName("cboTickets");
        cboDocumentos.setName("cboDocumentos");
        cboAncho.setName("cboAncho");
        chkAutomatico.setName("chkAutomatico");

        PrintService[] impresoras = Impresora.disponibles();
        for (JComboBox<String> cbo : java.util.List.of(cboTickets, cboDocumentos)) {
            cbo.addItem(PREDETERMINADA);
            for (PrintService s : impresoras) {
                cbo.addItem(s.getName());
            }
        }
        seleccionar(cboTickets, Terminal.getImpresoraTickets());
        seleccionar(cboDocumentos, Terminal.getImpresoraDocumentos());
        cboAncho.setSelectedIndex(Terminal.getAnchoTicket() == 58 ? 1 : 0);
        chkAutomatico.setSelected(Terminal.isImprimirAlVender());

        JPanel form = new JPanel(new GridBagLayout());
        form.setBorder(BorderFactory.createEmptyBorder(14, 14, 6, 14));
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(5, 5, 5, 5);
        c.anchor = GridBagConstraints.WEST;
        c.fill = GridBagConstraints.HORIZONTAL;
        int fila = 0;
        JButton pruebaTicket = new JButton("Imprimir prueba");
        pruebaTicket.setName("btnPruebaTicket");
        pruebaTicket.addActionListener(e -> prueba(true));
        JButton pruebaCarta = new JButton("Imprimir prueba");
        pruebaCarta.setName("btnPruebaCarta");
        pruebaCarta.addActionListener(e -> prueba(false));
        agregar(form, c, fila++, "Impresora de tickets:", cboTickets, pruebaTicket);
        agregar(form, c, fila++, "Ancho del papel del ticket:", cboAncho, null);
        agregar(form, c, fila++, "Impresora de facturas y crédito fiscal (carta):", cboDocumentos, pruebaCarta);
        c.gridx = 0;
        c.gridy = fila++;
        c.gridwidth = 3;
        form.add(chkAutomatico, c);
        if (impresoras.length == 0) {
            c.gridy = fila++;
            JLabel aviso = new JLabel("<html>No se encontró ninguna impresora instalada en este equipo. Instálela en Windows "
                    + "(Configuración &gt; Impresoras) y vuelva a abrir esta ventana.</html>");
            aviso.setForeground(new java.awt.Color(170, 60, 0));
            form.add(aviso, c);
        }

        JButton guardar = new JButton("Guardar");
        guardar.setName("btnGuardar");
        guardar.addActionListener(e -> guardar());
        JButton cancelar = new JButton("Cancelar");
        cancelar.addActionListener(e -> dispose());
        JPanel botones = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        botones.add(guardar);
        botones.add(cancelar);

        getContentPane().add(form, BorderLayout.CENTER);
        getContentPane().add(botones, BorderLayout.SOUTH);
        getRootPane().setDefaultButton(guardar);
        pack();
        setResizable(false);
        setLocationRelativeTo(padre);
    }

    private static void agregar(JPanel p, GridBagConstraints c, int fila, String etiqueta, java.awt.Component campo, JButton extra) {
        c.gridy = fila;
        c.gridwidth = 1;
        c.gridx = 0;
        c.weightx = 0;
        p.add(new JLabel(etiqueta), c);
        c.gridx = 1;
        c.weightx = 1;
        p.add(campo, c);
        if (extra != null) {
            c.gridx = 2;
            c.weightx = 0;
            p.add(extra, c);
        }
    }

    private static void seleccionar(JComboBox<String> cbo, String nombre) {
        cbo.setSelectedItem(nombre == null || nombre.isBlank() ? PREDETERMINADA : nombre);
        if (cbo.getSelectedIndex() < 0) {
            // La impresora guardada ya no existe en este equipo.
            cbo.addItem(nombre + " (no encontrada)");
            cbo.setSelectedIndex(cbo.getItemCount() - 1);
        }
    }

    private static String valor(JComboBox<String> cbo) {
        String v = (String) cbo.getSelectedItem();
        if (v == null || v.equals(PREDETERMINADA)) {
            return "";
        }
        return v.endsWith(" (no encontrada)") ? v.substring(0, v.length() - " (no encontrada)".length()) : v;
    }

    private int ancho() {
        return cboAncho.getSelectedIndex() == 1 ? 58 : 80;
    }

    private void guardar() {
        Terminal.setImpresoraTickets(valor(cboTickets));
        Terminal.setImpresoraDocumentos(valor(cboDocumentos));
        Terminal.setAnchoTicket(ancho());
        Terminal.setImprimirAlVender(chkAutomatico.isSelected());
        JOptionPane.showMessageDialog(this, "Configuración de impresión guardada para este equipo", getTitle(),
                JOptionPane.INFORMATION_MESSAGE);
        dispose();
    }

    /** Muestra la página de prueba con la impresora elegida (aunque aún no se haya guardado). */
    private void prueba(boolean ticket) {
        Documento doc = ticket ? Comprobantes.pruebaTicket(ancho()) : Comprobantes.pruebaCarta();
        doc.setImpresora(valor(ticket ? cboTickets : cboDocumentos));
        VistaPrevia.mostrar(this, doc);
    }
}
