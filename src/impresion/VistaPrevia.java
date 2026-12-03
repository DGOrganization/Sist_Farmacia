package impresion;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Window;
import java.awt.image.BufferedImage;
import java.awt.print.PageFormat;
import java.awt.print.PrinterException;
import javax.print.PrintService;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;

/** Muestra el comprobante tal como saldrá impreso, con botones Imprimir y Cerrar. */
public class VistaPrevia extends JDialog {

    private boolean impreso;

    public VistaPrevia(Component padre, Documento doc) {
        super(ventana(padre), "Vista previa - " + doc.titulo(), ModalityType.APPLICATION_MODAL);
        JPanel hojas = new JPanel();
        hojas.setLayout(new BoxLayout(hojas, BoxLayout.Y_AXIS));
        hojas.setBackground(new Color(128, 128, 128));
        hojas.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        double escala = doc.esTicket() ? 1.6 : 1.0;
        for (int i = 0; i < doc.paginas(); i++) {
            JLabel hoja = new JLabel(new ImageIcon(dibujar(doc, i, escala)));
            hoja.setAlignmentX(0.5f);
            hoja.setBorder(BorderFactory.createLineBorder(Color.DARK_GRAY));
            hoja.setName("hoja" + (i + 1));
            hojas.add(hoja);
            hojas.add(Box.createVerticalStrut(12));
        }
        JScrollPane scroll = new JScrollPane(hojas);
        scroll.getVerticalScrollBar().setUnitIncrement(24);

        PrintService servicio = Impresora.para(doc);
        JLabel destino = new JLabel(servicio == null ? "No hay impresoras instaladas" : "Impresora: " + servicio.getName());
        JButton imprimir = new JButton("Imprimir");
        imprimir.setName("btnImprimir");
        imprimir.setEnabled(servicio != null);
        imprimir.addActionListener(e -> {
            if (Impresora.imprimir(this, doc)) {
                impreso = true;
                dispose();
            }
        });
        JButton cerrar = new JButton("Cerrar");
        cerrar.setName("btnCerrar");
        cerrar.addActionListener(e -> dispose());
        JPanel botones = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        botones.add(destino);
        botones.add(Box.createHorizontalStrut(16));
        botones.add(imprimir);
        botones.add(cerrar);

        getContentPane().add(scroll, BorderLayout.CENTER);
        getContentPane().add(botones, BorderLayout.SOUTH);
        getRootPane().setDefaultButton(imprimir.isEnabled() ? imprimir : cerrar);
        pack();
        Dimension pantalla = getToolkit().getScreenSize();
        setSize(Math.min(getWidth() + 30, pantalla.width - 80), Math.min(getHeight(), pantalla.height - 80));
        setLocationRelativeTo(padre);
    }

    /** Verdadero si el usuario imprimió el documento desde la vista previa. */
    public boolean isImpreso() {
        return impreso;
    }

    public static boolean mostrar(Component padre, Documento doc) {
        VistaPrevia v = new VistaPrevia(padre, doc);
        v.setVisible(true);
        return v.isImpreso();
    }

    /** Dibuja una página del documento en una imagen (blanca, del tamaño del papel). */
    public static BufferedImage dibujar(Documento doc, int pagina, double escala) {
        PageFormat pf = doc.formato();
        int w = (int) Math.ceil(pf.getWidth() * escala);
        int h = (int) Math.ceil(pf.getHeight() * escala);
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, w, h);
        g.setColor(Color.BLACK);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.scale(escala, escala);
        try {
            doc.print(g, pf, pagina);
        } catch (PrinterException ex) {
            g.drawString(ex.getMessage(), 10, 20);
        }
        g.dispose();
        return img;
    }

    static Window ventana(Component c) {
        return c == null ? null : c instanceof Window w ? w : SwingUtilities.getWindowAncestor(c);
    }
}
