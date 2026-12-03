package impresion;

import java.awt.print.PageFormat;
import java.awt.print.Printable;

/** Comprobante imprimible: ticket (rollo térmico) u hoja carta (factura, crédito fiscal). */
public abstract class Documento implements Printable {

    /** Tamaño de papel y área imprimible. */
    public abstract PageFormat formato();

    /** Verdadero si va a la impresora de tickets; falso si va a la de documentos (carta). */
    public abstract boolean esTicket();

    /** Nombre del trabajo de impresión y título de la vista previa. */
    public abstract String titulo();

    public abstract int paginas();

    private String impresora;

    /** Impresora elegida para este documento (null = la configurada en el equipo; "" = la predeterminada). */
    public String getImpresora() {
        return impresora;
    }

    public Documento setImpresora(String nombre) {
        this.impresora = nombre;
        return this;
    }

    /** Milímetros a puntos de impresión (1/72 de pulgada). */
    static double mm(double milimetros) {
        return milimetros * 72 / 25.4;
    }
}
