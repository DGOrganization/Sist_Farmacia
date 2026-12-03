package impresion;

import configuracion.Gestionar;
import entidades.Cliente;
import entidades.DetalleVenta;
import entidades.MovimientoCaja;
import entidades.ResumenCaja;
import entidades.TurnoCaja;
import entidades.Venta;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/** Arma el contenido de cada comprobante a partir de los datos de la venta o del corte. */
public final class Comprobantes {

    private Comprobantes() {
    }

    private static final SimpleDateFormat FECHA = new SimpleDateFormat("dd/MM/yyyy");
    private static final SimpleDateFormat FECHA_HORA = new SimpleDateFormat("dd/MM/yyyy hh:mm a");
    private static final SimpleDateFormat HORA = new SimpleDateFormat("hh:mm a");

    private static String empresa(String clave) {
        String v = new Gestionar().Leer("Empresa", clave);
        return v == null ? "" : v.trim();
    }

    /** Nombre, dirección y datos fiscales de la empresa (Configuración > Datos de Empresa). */
    static List<String> encabezadoEmpresa() {
        List<String> res = new ArrayList<>();
        res.add(empresa("nombre").isEmpty() ? "Farmacia" : empresa("nombre"));
        if (!empresa("direccion").isEmpty()) {
            res.add(empresa("direccion"));
        }
        String tels = unir(" / ", empresa("telefono"), empresa("celular"));
        if (!tels.isEmpty()) {
            res.add("Tel. " + tels);
        }
        String fiscal = unir("   ", empresa("nit").isEmpty() ? "" : "NIT: " + empresa("nit"),
                empresa("nrc").isEmpty() ? "" : "NRC: " + empresa("nrc"));
        if (!fiscal.isEmpty()) {
            res.add(fiscal);
        }
        if (!empresa("email").isEmpty()) {
            res.add(empresa("email"));
        }
        return res;
    }

    private static String unir(String sep, String... partes) {
        StringBuilder sb = new StringBuilder();
        for (String p : partes) {
            if (p != null && !p.isBlank()) {
                sb.append(sb.length() > 0 ? sep : "").append(p.trim());
            }
        }
        return sb.toString();
    }

    private static String dinero(BigDecimal v) {
        return Ticket.dinero(v);
    }

    private static String menos(BigDecimal v) {
        return v == null || v.signum() == 0 ? dinero(BigDecimal.ZERO) : "-" + dinero(v);
    }

    private static String numero(BigDecimal v) {
        if (v == null) {
            return "0";
        }
        BigDecimal s = v.stripTrailingZeros();
        return s.scale() < 0 ? s.setScale(0).toPlainString() : s.toPlainString();
    }

    private static BigDecimal cero(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }

    private static String descripcion(DetalleVenta d) {
        if (d.getInventario() == null) {
            return "";
        }
        String nombre = d.getInventario().getArticulo() != null ? d.getInventario().getArticulo().toString() : d.getInventario().toString();
        return d.getDescuento() > 0 ? nombre + " (desc. " + d.getDescuento() + "%)" : nombre;
    }

    private static String nombreTipo(Venta v) {
        int tipo = v.getTipo() == null ? 1 : v.getTipo().getId();
        return switch (tipo) {
            case 2 -> "Factura";
            case 3 -> "Crédito Fiscal";
            default -> "Ticket";
        };
    }

    private static Date fecha(Venta v) {
        return v.getFecha() == null ? new Date() : v.getFecha();
    }

    /** Ticket o documento carta según el tipo de la venta. */
    public static Documento venta(Venta v) {
        int tipo = v.getTipo() == null ? 1 : v.getTipo().getId();
        return switch (tipo) {
            case 2 -> factura(v);
            case 3 -> creditoFiscal(v);
            default -> ticketVenta(v);
        };
    }

    public static Ticket ticketVenta(Venta v) {
        Ticket t = new Ticket("Ticket " + v.getNFactura());
        List<String> emp = encabezadoEmpresa();
        t.titulo(emp.get(0));
        for (int i = 1; i < emp.size(); i++) {
            t.centro(emp.get(i));
        }
        t.separador();
        t.fila(nombreTipo(v).toUpperCase() + " N°", v.getNFactura(), true);
        t.fila("Fecha", FECHA_HORA.format(fecha(v)));
        if (v.getEmpleado() != null) {
            t.texto("Atendió: " + v.getEmpleado());
        }
        Cliente c = v.getCliente() == null ? new Cliente() : v.getCliente();
        t.texto("Cliente: " + c);
        if (!v.isEstado() && v.getId() > 0) {
            t.titulo("*** VENTA ANULADA ***");
        }
        t.separador();
        for (DetalleVenta d : v.getDetalle()) {
            t.texto(descripcion(d));
            String calculo = "  " + numero(d.getCantidad()) + " x " + dinero(d.getPrecio());
            t.fila(calculo, dinero(d.getImporte()));
        }
        t.separador();
        BigDecimal iva = cero(v.getIva());
        if (iva.signum() > 0) {
            t.fila("Subtotal", dinero(v.getSubtotal()));
            t.fila("IVA 13%", dinero(iva));
        }
        t.fila("TOTAL", dinero(v.getTotal()), true);
        if (v.getCambio() != null) {
            t.fila("Efectivo", dinero(cero(v.getTotal()).add(v.getCambio())));
            t.fila("Cambio", dinero(v.getCambio()));
        }
        if (v.getLetras() != null && !v.getLetras().isBlank()) {
            t.texto("Son: " + v.getLetras());
        }
        t.separador();
        int articulos = v.getDetalle().size();
        t.centro(articulos + (articulos == 1 ? " producto" : " productos"));
        t.centro("¡Gracias por su compra!");
        t.blanco();
        return t;
    }

    private static DocumentoCarta carta(Venta v, String titulo, String recuadro) {
        DocumentoCarta doc = new DocumentoCarta(titulo + " " + v.getNFactura(), recuadro, v.getNFactura(),
                FECHA.format(fecha(v)), encabezadoEmpresa());
        for (DetalleVenta d : v.getDetalle()) {
            doc.item(numero(d.getCantidad()), descripcion(d), dinero(d.getPrecio()), dinero(d.getImporte()));
        }
        doc.letras(v.getLetras()).atendio(v.getEmpleado() == null ? "" : v.getEmpleado().toString());
        doc.anulado(!v.isEstado() && v.getId() > 0);
        return doc;
    }

    private static String direccion(Cliente c) {
        if (c.esConsumidorFinal()) {
            return "";
        }
        return unir(", ", c.getDireccion(), c.getDistrito() == null ? "" : c.getDistrito().toString());
    }

    /** Factura de consumidor final: los precios ya incluyen el IVA. */
    public static DocumentoCarta factura(Venta v) {
        DocumentoCarta doc = carta(v, "Factura", "FACTURA\nCONSUMIDOR FINAL");
        Cliente c = v.getCliente() == null ? new Cliente() : v.getCliente();
        doc.cliente("Cliente", c.toString());
        doc.cliente("DUI / NIT", c.esConsumidorFinal() ? "" : unir(" / ", c.getDui(), c.getNit()));
        doc.cliente("Dirección", direccion(c));
        doc.cliente("Condición", "Contado");
        doc.total("Sumas", dinero(v.getSubtotal() == null ? v.getTotal() : v.getSubtotal()));
        doc.total("Total", dinero(v.getTotal()));
        return doc;
    }

    /** Comprobante de Crédito Fiscal: precios sin IVA y el 13% desglosado. */
    public static DocumentoCarta creditoFiscal(Venta v) {
        DocumentoCarta doc = carta(v, "Crédito Fiscal", "COMPROBANTE DE\nCRÉDITO FISCAL");
        Cliente c = v.getCliente() == null ? new Cliente() : v.getCliente();
        doc.cliente("Cliente", c.toString());
        doc.cliente("NRC", c.getNrc());
        doc.cliente("Dirección", direccion(c));
        doc.cliente("NIT", c.getNit());
        doc.cliente("Giro", c.getGiro());
        doc.cliente("Condición", "Contado");
        BigDecimal sumas = v.getSubtotal() == null ? cero(v.getTotal()).subtract(cero(v.getIva())) : v.getSubtotal();
        doc.total("Sumas", dinero(sumas));
        doc.total("13% IVA", dinero(v.getIva()));
        doc.total("Subtotal", dinero(sumas.add(cero(v.getIva()))));
        doc.total("Total", dinero(v.getTotal()));
        return doc;
    }

    /**
     * Corte de caja en ticket.
     *
     * @param turno turno cortado, o null para el corte del día
     * @param dia fecha del corte del día (si turno es null)
     * @param contado efectivo contado al cerrar (null si el turno sigue abierto)
     */
    public static Ticket corte(TurnoCaja turno, Date dia, ResumenCaja r, BigDecimal contado, BigDecimal diferencia) {
        Ticket t = new Ticket(turno == null ? "Corte del día" : "Corte de caja");
        t.titulo(encabezadoEmpresa().get(0));
        t.titulo(turno == null ? "CORTE DEL DÍA" : contado == null ? "CORTE DE CAJA (PARCIAL)" : "CORTE DE CAJA - CIERRE");
        t.separador();
        if (turno != null) {
            t.fila("Caja", turno.getNombreCaja());
            t.fila("Turno N°", String.valueOf(turno.getId()));
            t.texto("Cajero: " + turno.getNombreEmpleado());
            if (turno.getApertura() != null) {
                t.fila("Apertura", FECHA_HORA.format(turno.getApertura()));
            }
            t.fila(contado == null ? "Corte" : "Cierre", FECHA_HORA.format(new Date()));
        } else {
            t.fila("Fecha", FECHA.format(dia == null ? new Date() : dia));
            t.fila("Impreso", FECHA_HORA.format(new Date()));
        }
        t.separador();
        t.negrita("DINERO EN CAJA");
        t.fila("Fondo inicial", dinero(r.getFondo()));
        t.fila("Ventas (" + r.getNumeroVentas() + ")", dinero(r.getVentas()));
        t.fila("Devoluciones", menos(r.getDevoluciones()));
        t.fila("Entradas", dinero(r.getEntradas()));
        t.fila("Salidas", menos(r.getSalidas()));
        t.fila("EFECTIVO ESPERADO", dinero(r.getEsperado()), true);
        if (contado != null) {
            t.fila("Efectivo contado", dinero(contado));
            BigDecimal dif = diferencia == null ? contado.subtract(r.getEsperado()) : diferencia;
            t.fila(dif.signum() == 0 ? "Diferencia" : dif.signum() > 0 ? "Sobrante" : "Faltante", dinero(dif.abs()), true);
        }
        t.separador();
        t.fila("Ventas netas", dinero(r.getVentasNetas()));
        t.fila("Ganancia estimada", dinero(r.getGanancia()));
        if (!r.getMovimientos().isEmpty()) {
            t.separador();
            t.negrita("ENTRADAS Y SALIDAS");
            for (MovimientoCaja m : r.getMovimientos()) {
                String hora = m.getFecha() == null ? "" : HORA.format(m.getFecha()) + " ";
                t.fila(hora + (m.isEntrada() ? "Entrada" : "Salida"), m.isEntrada() ? dinero(m.getMonto()) : menos(m.getMonto()));
                t.texto("  " + m.getConcepto());
            }
        }
        t.blanco();
        t.blanco();
        t.centro("_".repeat(Math.min(24, t.getColumnas())));
        t.centro("Firma del cajero");
        t.blanco();
        t.blanco();
        t.centro("_".repeat(Math.min(24, t.getColumnas())));
        t.centro("Firma del supervisor");
        return t;
    }

    /** Comprobante de una entrada o salida de efectivo. */
    public static Ticket movimiento(TurnoCaja turno, MovimientoCaja m, String empleado) {
        Ticket t = new Ticket(m.isEntrada() ? "Entrada de efectivo" : "Salida de efectivo");
        t.titulo(encabezadoEmpresa().get(0));
        t.titulo(m.isEntrada() ? "ENTRADA DE EFECTIVO" : "SALIDA DE EFECTIVO");
        t.separador();
        if (turno != null) {
            t.fila("Caja", turno.getNombreCaja());
            t.fila("Turno N°", String.valueOf(turno.getId()));
        }
        t.fila("Fecha", FECHA_HORA.format(new Date()));
        t.texto("Registró: " + empleado);
        t.separador();
        t.fila("MONTO", dinero(m.getMonto().setScale(2, RoundingMode.HALF_UP)), true);
        t.texto("Concepto: " + m.getConcepto());
        t.blanco();
        t.blanco();
        t.centro("_".repeat(Math.min(24, t.getColumnas())));
        t.centro(m.isEntrada() ? "Entregó" : "Recibió");
        return t;
    }

    /** Página de prueba para Configurar Impresora. */
    public static Ticket pruebaTicket(int anchoMm) {
        Ticket t = new Ticket("Prueba de impresora", anchoMm);
        t.titulo(encabezadoEmpresa().get(0));
        t.titulo("PRUEBA DE IMPRESIÓN");
        t.separador();
        t.texto("Papel de " + anchoMm + " mm, " + t.getColumnas() + " caracteres por línea:");
        t.texto("1234567890".repeat(5).substring(0, t.getColumnas()));
        t.fila("Producto de ejemplo", dinero(new BigDecimal("12.50")));
        t.fila("TOTAL", dinero(new BigDecimal("12.50")), true);
        t.separador();
        t.centro("Si ve esta línea completa,");
        t.centro("el ancho está bien configurado.");
        return t;
    }

    public static DocumentoCarta pruebaCarta() {
        DocumentoCarta doc = new DocumentoCarta("Prueba de impresora", "PRUEBA DE\nIMPRESIÓN", "0000",
                FECHA.format(new Date()), encabezadoEmpresa());
        doc.cliente("Cliente", "Consumidor final").cliente("Condición", "Contado");
        doc.item("1", "Producto de ejemplo", "$12.50", "$12.50");
        doc.total("Total", "$12.50").letras("DOCE 50/100 DÓLARES");
        return doc;
    }
}
