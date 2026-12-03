package impresion;

import configuracion.Terminal;
import java.awt.Component;
import java.awt.print.PrinterException;
import java.awt.print.PrinterJob;
import javax.print.PrintService;
import javax.print.PrintServiceLookup;
import javax.swing.JOptionPane;

/** Busca la impresora configurada en este equipo y envía los comprobantes. */
public final class Impresora {

    private Impresora() {
    }

    public static PrintService[] disponibles() {
        return PrintServiceLookup.lookupPrintServices(null, null);
    }

    /** Impresora con ese nombre; si no está o el nombre es vacío, la predeterminada del sistema. */
    public static PrintService buscar(String nombre) {
        if (nombre != null && !nombre.isBlank()) {
            for (PrintService s : disponibles()) {
                if (s.getName().equals(nombre)) {
                    return s;
                }
            }
        }
        PrintService predeterminada = PrintServiceLookup.lookupDefaultPrintService();
        if (predeterminada != null) {
            return predeterminada;
        }
        PrintService[] todas = disponibles();
        return todas.length > 0 ? todas[0] : null;
    }

    /** Impresora a la que irá el documento según la configuración del equipo. */
    public static PrintService para(Documento doc) {
        if (doc.getImpresora() != null) {
            return buscar(doc.getImpresora());
        }
        return buscar(doc.esTicket() ? Terminal.getImpresoraTickets() : Terminal.getImpresoraDocumentos());
    }

    /** Imprime sin preguntar. Devuelve falso (y avisa) si no hay impresora o falla la impresión. */
    public static boolean imprimir(Component padre, Documento doc) {
        PrintService servicio = para(doc);
        if (servicio == null) {
            JOptionPane.showMessageDialog(padre,
                    "No hay ninguna impresora instalada en este equipo.\nInstálela en Windows y elíjala en Configuración > Configurar Impresora.",
                    doc.titulo(), JOptionPane.WARNING_MESSAGE);
            return false;
        }
        try {
            PrinterJob job = PrinterJob.getPrinterJob();
            job.setPrintService(servicio);
            job.setJobName(doc.titulo());
            job.setPrintable(doc, doc.formato());
            job.print();
            return true;
        } catch (PrinterException ex) {
            JOptionPane.showMessageDialog(padre,
                    "No se pudo imprimir en \"" + servicio.getName() + "\":\n" + ex.getMessage(),
                    doc.titulo(), JOptionPane.ERROR_MESSAGE);
            return false;
        }
    }
}
