/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package Vista;

import configuracion.Gestionar;
import controlador.Venta_controlador;
import entidades.Cliente;
import entidades.DetalleVenta;
import entidades.Inventario;
import entidades.Precio;
import entidades.Tipo_Venta;
import entidades.Venta;
import java.awt.Frame;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.io.File;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JOptionPane;
import javax.swing.Timer;
import javax.swing.table.DefaultTableModel;

/**
 *
 * @author Gerard
 */
public class frmVentas extends javax.swing.JInternalFrame {
    private Cliente clienteActual;
    private final Venta_controlador controlador;

    /**
     * Creates new form frmVentas
     */
    public frmVentas() {
        initComponents();
        jTableDetalleVenta.setDefaultRenderer(Object.class, new RenderizadorBoton());
        jTableDetalleVenta.setRowHeight(25);
        Object[] columnas = {"Producto", "Cantidad", "Descuento (%)", "Precio ($)", "Importe", "¿Quitar?"};
        DefaultTableModel modelo = new DefaultTableModelImpl();
        modelo.setColumnIdentifiers(columnas);
        jTableDetalleVenta.setModel(modelo);
        txtEmpleado.setText(frmMenu.usuarioActual.getEmpleado().toString());
        controlador = new Venta_controlador();
        consumidorFinal();
        // Menú del campo cliente: volver a "Consumidor final" o buscar un cliente.
        javax.swing.JPopupMenu menuCliente = new javax.swing.JPopupMenu();
        javax.swing.JMenuItem itemCF = new javax.swing.JMenuItem("Consumidor final");
        itemCF.addActionListener(e -> consumidorFinal());
        javax.swing.JMenuItem itemBuscar = new javax.swing.JMenuItem("Buscar cliente...");
        itemBuscar.addActionListener(e -> elegirCliente());
        menuCliente.add(itemCF);
        menuCliente.add(itemBuscar);
        txtCliente.setComponentPopupMenu(menuCliente);
        txtCliente.setToolTipText("Clic para elegir un cliente; clic derecho o Supr para volver a Consumidor final");
        txtCliente.addKeyListener(new java.awt.event.KeyAdapter() {
            @Override
            public void keyPressed(java.awt.event.KeyEvent e) {
                if (e.getKeyCode() == java.awt.event.KeyEvent.VK_DELETE || e.getKeyCode() == java.awt.event.KeyEvent.VK_BACK_SPACE) {
                    consumidorFinal();
                }
            }
        });
        prepararNumero();
        ActionListener updateClockAction = (ActionEvent e) -> {
            Locale local = Locale.of("es", "SV");
            SimpleDateFormat formateador = new SimpleDateFormat("dd 'de' MMMM 'de' yyyy - hh:mm:ss a", local);
            lblReloj.setText(formateador.format(new Date()).trim()); 
        };
        Timer t = new Timer(100, updateClockAction);
        t.start();
        configurarAtajos();
    }

    // ------------------------------------------------------------------ venta rápida con teclado

    /** Campo de código rápido: se escanea o escribe el código y Enter agrega el producto. */
    private final javax.swing.JTextField txtCodigoRapido = new javax.swing.JTextField(16);

    /** Teclas de la pantalla: {tecla, descripción, texto corto de la barra}. */
    static final String[][] TECLAS = {
        {"Enter", "En el código: agrega el producto. Escriba 3*código para agregar 3 unidades;"
            + " si no hay un código igual, abre la búsqueda con lo escrito", "agregar"},
        {"F1", "Esta ayuda", "ayuda"},
        {"F2", "Buscar producto (doble clic o Enter para agregarlo)", "buscar"},
        {"F3", "Elegir cliente", "cliente"},
        {"F4", "Cambiar la cantidad del producto seleccionado (o del último agregado)", "cantidad"},
        {"F5", "Cambiar el precio del producto seleccionado", "precio"},
        {"F6", "Descuento del producto seleccionado", "descuento"},
        {"F7", "Cambiar el tipo de documento (Ticket, Factura, Crédito Fiscal)", "documento"},
        {"+ / -", "En la tabla: suma o resta una unidad al producto seleccionado", "±1"},
        {"Supr", "En la tabla: quita el producto seleccionado", "quitar"},
        {"F12", "Cobrar y registrar la venta", "cobrar"},
        {"Esc", "Vuelve al campo de código", "código"}
    };

    private void configurarAtajos() {
        txtCodigoRapido.setName("txtCodigoRapido");
        txtCodigoRapido.setFont(txtCodigoRapido.getFont().deriveFont(java.awt.Font.BOLD, 16f));
        txtCodigoRapido.setToolTipText("Código del producto (o lector de código de barras) y Enter. 3*código agrega 3 unidades.");
        txtCodigoRapido.addActionListener(e -> agregarPorCodigo(txtCodigoRapido.getText()));
        javax.swing.JLabel lblCodigoRapido = new javax.swing.JLabel("Código:");
        lblCodigoRapido.setFont(lblCodigoRapido.getFont().deriveFont(java.awt.Font.BOLD, 14f));
        javax.swing.JLabel ayuda = new javax.swing.JLabel(Atajos.leyenda(TECLAS));
        ayuda.setName("lblTeclas");
        javax.swing.JPanel barra = new javax.swing.JPanel(new java.awt.BorderLayout(8, 0));
        barra.setBorder(javax.swing.BorderFactory.createEmptyBorder(6, 10, 6, 10));
        barra.add(Ui.fila(lblCodigoRapido, txtCodigoRapido), java.awt.BorderLayout.WEST);
        barra.add(ayuda, java.awt.BorderLayout.CENTER);
        java.awt.Container original = getContentPane();
        javax.swing.JPanel nuevo = new javax.swing.JPanel(new java.awt.BorderLayout());
        setContentPane(nuevo);
        nuevo.add(barra, java.awt.BorderLayout.NORTH);
        nuevo.add(original, java.awt.BorderLayout.CENTER);

        javax.swing.JComponent raiz = getRootPane();
        Atajos.tecla(raiz, "F1", () -> Atajos.mostrarAyuda(this, getTitle(), TECLAS));
        Atajos.tecla(raiz, "F2", this::buscarProducto);
        Atajos.tecla(raiz, "F3", this::elegirCliente);
        Atajos.tecla(raiz, "F4", () -> { if (seleccionarFilaActual()) cambiarCantidad(); });
        Atajos.tecla(raiz, "F5", () -> { if (seleccionarFilaActual()) cambiarPrecio(); });
        Atajos.tecla(raiz, "F6", () -> { if (seleccionarFilaActual()) cambiarDescuento(); });
        Atajos.tecla(raiz, "F7", () -> cboTipoVenta.setSelectedIndex((cboTipoVenta.getSelectedIndex() + 1) % cboTipoVenta.getItemCount()));
        Atajos.tecla(raiz, "F12", () -> btnGuardarVenta.doClick());
        Atajos.tecla(raiz, "ESCAPE", this::enfocarCodigo);
        Atajos.teclaEn(jTableDetalleVenta, "DELETE", () -> btnQuitarProducto.doClick());
        Atajos.teclaEn(jTableDetalleVenta, "typed +", () -> sumarUnidad(BigDecimal.ONE));
        Atajos.teclaEn(jTableDetalleVenta, "ADD", () -> sumarUnidad(BigDecimal.ONE));
        Atajos.teclaEn(jTableDetalleVenta, "typed -", () -> sumarUnidad(BigDecimal.ONE.negate()));
        Atajos.teclaEn(jTableDetalleVenta, "SUBTRACT", () -> sumarUnidad(BigDecimal.ONE.negate()));
        btnBuscarProducto.setToolTipText("Buscar producto (F2)");
        btnBuscarCliente.setToolTipText("Elegir cliente (F3)");
        btnCambiarCant.setToolTipText("Cambiar cantidad (F4)");
        btnSeleccionarPrecio.setToolTipText("Cambiar precio (F5)");
        btnHacerDescuento.setToolTipText("Descuento (F6)");
        btnQuitarProducto.setToolTipText("Quitar producto (Supr en la tabla)");
        btnGuardarVenta.setToolTipText("Cobrar y registrar la venta (F12)");
        addInternalFrameListener(new javax.swing.event.InternalFrameAdapter() {
            @Override
            public void internalFrameActivated(javax.swing.event.InternalFrameEvent e) {
                enfocarCodigo();
            }
        });
    }

    private void enfocarCodigo() {
        javax.swing.SwingUtilities.invokeLater(() -> {
            txtCodigoRapido.requestFocusInWindow();
            txtCodigoRapido.selectAll();
        });
    }

    /** Selecciona la fila marcada o, si no hay ninguna, la última agregada. Falso si la tabla está vacía. */
    private boolean seleccionarFilaActual() {
        int n = jTableDetalleVenta.getRowCount();
        if (n == 0) {
            JOptionPane.showMessageDialog(this, "Agregue un producto primero", getTitle(), JOptionPane.INFORMATION_MESSAGE);
            enfocarCodigo();
            return false;
        }
        if (jTableDetalleVenta.getSelectedRow() < 0) {
            jTableDetalleVenta.setRowSelectionInterval(n - 1, n - 1);
        }
        return true;
    }

    private static final java.util.regex.Pattern CANTIDAD_CODIGO =
            java.util.regex.Pattern.compile("^(\\d+(?:[.,]\\d+)?)\\s*[*xX]\\s*(.+)$");

    /**
     * Agrega el producto cuyo código es exactamente el escrito ("3*código" agrega 3). Si no hay
     * ninguno (o hay varios, en distintas bodegas) abre la búsqueda con lo escrito.
     */
    void agregarPorCodigo(String texto) {
        String t = texto == null ? "" : texto.trim();
        if (t.isEmpty()) {
            buscarProducto();
            return;
        }
        BigDecimal cantidad = BigDecimal.ONE;
        java.util.regex.Matcher m = CANTIDAD_CODIGO.matcher(t);
        if (m.matches()) {
            cantidad = new BigDecimal(m.group(1).replace(',', '.'));
            t = m.group(2).trim();
            if (cantidad.signum() <= 0) {
                JOptionPane.showMessageDialog(this, "La cantidad debe ser mayor que cero", getTitle(), JOptionPane.WARNING_MESSAGE);
                enfocarCodigo();
                return;
            }
        }
        String codigo = t;
        List<Inventario> iguales = new controlador.Inventario_controlador().Obtener().stream()
                .filter(i -> i.isEstado() && i.getCodigoInterno() != null && i.getCodigoInterno().trim().equalsIgnoreCase(codigo))
                .toList();
        if (iguales.size() == 1) {
            agregar(iguales.get(0), cantidad);
            txtCodigoRapido.setText("");
        } else {
            Inventario elegido = elegirProducto(codigo);
            if (elegido != null) {
                agregar(elegido, cantidad);
                txtCodigoRapido.setText("");
            }
        }
        enfocarCodigo();
    }

    /** F2: búsqueda de productos (con lo escrito en el código, si hay algo). */
    private void buscarProducto() {
        Inventario elegido = elegirProducto(txtCodigoRapido.getText());
        if (elegido != null) {
            agregar(elegido, BigDecimal.ONE);
            txtCodigoRapido.setText("");
        }
        enfocarCodigo();
    }

    private Inventario elegirProducto(String texto) {
        Frame f = JOptionPane.getFrameForComponent(this);
        frmAgregarProducto frm = new frmAgregarProducto(f, true);
        frm.buscar(texto);
        frm.setLocationRelativeTo(null);
        frm.setVisible(true);
        Inventario sel = frm.getInv_seleccion();
        frm.dispose();
        return sel == null || sel.getId() == 0 ? null : sel;
    }

    /**
     * Agrega el producto a la venta. Si ya está en la lista, suma la cantidad a esa fila (así el
     * lector de códigos puede escanear dos veces el mismo producto). Respeta la existencia.
     */
    void agregar(Inventario inv, BigDecimal cantidad) {
        DefaultTableModel modelo = (DefaultTableModel) jTableDetalleVenta.getModel();
        BigDecimal existencia = inv.getStock() == null ? BigDecimal.ZERO : inv.getStock();
        int fila = -1;
        for (int i = 0; i < modelo.getRowCount(); i++) {
            if (((Inventario) modelo.getValueAt(i, 0)).getId() == inv.getId()) {
                fila = i;
                break;
            }
        }
        BigDecimal actual = fila < 0 ? BigDecimal.ZERO : new BigDecimal(modelo.getValueAt(fila, 1).toString());
        BigDecimal nueva = actual.add(cantidad);
        if (existencia.signum() <= 0) {
            JOptionPane.showMessageDialog(this, "No hay existencias del producto " + inv + " para vender",
                    getTitle(), JOptionPane.WARNING_MESSAGE);
            return;
        }
        if (nueva.compareTo(existencia) > 0) {
            JOptionPane.showMessageDialog(this, "No hay suficiente existencia de " + inv + ": hay "
                    + existencia.stripTrailingZeros().toPlainString()
                    + (fila >= 0 ? " y ya hay " + actual.stripTrailingZeros().toPlainString() + " en la venta" : ""),
                    getTitle(), JOptionPane.WARNING_MESSAGE);
            return;
        }
        if (fila < 0) {
            BigDecimal precio = inv.getPrecio().get(0).getCantidad();
            Object cant = cantidad.compareTo(BigDecimal.ONE) == 0 ? (Object) 1 : cantidad.stripTrailingZeros().toPlainString();
            modelo.addRow(new Object[]{inv, cant, 0, precio, precio.multiply(cantidad).setScale(2, RoundingMode.HALF_UP),
                new JButton("¿Quitar?")});
            fila = modelo.getRowCount() - 1;
        } else {
            modelo.setValueAt(nueva.stripTrailingZeros().toPlainString(), fila, 1);
            recalcularFila(modelo, fila);
        }
        jTableDetalleVenta.setRowSelectionInterval(fila, fila);
        jTableDetalleVenta.scrollRectToVisible(jTableDetalleVenta.getCellRect(fila, 0, true));
        mostrarProducto(inv);
        calcularTotal();
    }

    /** + y - en la tabla: una unidad más o menos (no baja de 1 ni pasa de la existencia). */
    private void sumarUnidad(BigDecimal paso) {
        int fila = jTableDetalleVenta.getSelectedRow();
        if (fila < 0) {
            return;
        }
        DefaultTableModel modelo = (DefaultTableModel) jTableDetalleVenta.getModel();
        Inventario inv = (Inventario) modelo.getValueAt(fila, 0);
        BigDecimal nueva = new BigDecimal(modelo.getValueAt(fila, 1).toString()).add(paso);
        BigDecimal existencia = inv.getStock() == null ? BigDecimal.ZERO : inv.getStock();
        if (nueva.signum() <= 0) {
            return;
        }
        if (nueva.compareTo(existencia) > 0) {
            java.awt.Toolkit.getDefaultToolkit().beep();
            return;
        }
        modelo.setValueAt(nueva.stripTrailingZeros().toPlainString(), fila, 1);
        recalcularFila(modelo, fila);
        jTableDetalleVenta.setRowSelectionInterval(fila, fila);
    }

    private void mostrarProducto(Inventario inv) {
        if (inv.getImagen() == null || inv.getImagen().getId() == 0) {
            setImagen("");
        } else {
            setImagen(inv.getImagen().getUrl());
        }
        lblProducto.setText(inv.getArticulo().toString());
        lblCodigo.setText(inv.getCodigoInterno());
    }
    

    /** Venta sin cliente registrado (ticket o factura de consumidor final). */
    private void consumidorFinal() {
        clienteActual = new Cliente();
        txtCliente.setText(clienteActual.toString());
    }

    /** Abre la búsqueda de clientes; si se cancela, se conserva el cliente actual. */
    private void elegirCliente() {
        Frame f = JOptionPane.getFrameForComponent(this);
        frmAgregarCliente frm = new frmAgregarCliente(f, true);
        frm.setVisible(true);
        if (frm.getCliente() != null && frm.getCliente().getId() != 0) {
            clienteActual = frm.getCliente();
            txtCliente.setText(clienteActual.toString());
        }
        frm.dispose();
    }

    private int tipoDocumento() {
        // 1 Ticket, 2 Factura, 3 Crédito Fiscal: mismo orden que la tabla tipoventas.
        return cboTipoVenta.getSelectedIndex() + 1;
    }

    /** El ticket se numera solo; la factura y el crédito fiscal sugieren el siguiente número del talonario. */
    private void prepararNumero() {
        if (tipoDocumento() == 1) {
            jLabel20.setText("N° de Ticket:");
            txtNFactura.setText("");
            txtNFactura.setEnabled(false);
            txtNFactura.setToolTipText("Se asigna automáticamente al guardar");
        } else {
            jLabel20.setText(tipoDocumento() == 2 ? "N° de Factura:" : "N° de CCF:");
            txtNFactura.setEnabled(true);
            txtNFactura.setText(controlador.SiguienteNumero(tipoDocumento()));
            txtNFactura.setToolTipText("Número impreso en el formulario del talonario; se sugiere el siguiente");
        }
    }

    /** El Crédito Fiscal requiere NRC, NIT y giro del cliente: si faltan, se piden y se guardan. */
    private boolean completarDatosFiscales() {
        modelo.Cliente_modelo cm = new modelo.Cliente_modelo();
        cm.CargarDatosFiscales(clienteActual);
        if (clienteActual.tieneDatosFiscales()) {
            return true;
        }
        javax.swing.JTextField txtNrc = new javax.swing.JTextField(clienteActual.getNrc() == null ? "" : clienteActual.getNrc(), 18);
        txtNrc.setName("txtNrc");
        javax.swing.JTextField txtNit = new javax.swing.JTextField(clienteActual.getNit() == null ? "" : clienteActual.getNit().trim(), 18);
        txtNit.setName("txtNit");
        javax.swing.JTextField txtGiro = new javax.swing.JTextField(clienteActual.getGiro() == null ? "" : clienteActual.getGiro(), 28);
        txtGiro.setName("txtGiro");
        javax.swing.JPanel panel = new javax.swing.JPanel(new java.awt.GridLayout(0, 1, 4, 4));
        panel.add(new javax.swing.JLabel("<html>Para emitir Crédito Fiscal a <b>" + clienteActual + "</b> complete sus datos:</html>"));
        panel.add(new javax.swing.JLabel("NRC:"));
        panel.add(txtNrc);
        panel.add(new javax.swing.JLabel("NIT:"));
        panel.add(txtNit);
        panel.add(new javax.swing.JLabel("Giro o actividad económica:"));
        panel.add(txtGiro);
        while (true) {
            int op = JOptionPane.showConfirmDialog(this, panel, "Datos para Crédito Fiscal", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
            if (op != JOptionPane.OK_OPTION) {
                return false;
            }
            clienteActual.setNrc(txtNrc.getText().trim());
            clienteActual.setNit(txtNit.getText().trim());
            clienteActual.setGiro(txtGiro.getText().trim());
            if (cm.GuardarDatosFiscales(this, clienteActual)) {
                return true;
            }
        }
    }

    /** Imprime el comprobante de la venta recién registrada según la configuración del equipo. */
    private void imprimirComprobante(Venta venta) {
        impresion.Documento doc = impresion.Comprobantes.venta(venta);
        String mensaje = "Venta registrada: " + cboTipoVenta.getItemAt(venta.getTipo().getId() - 1) + " N° " + venta.getNFactura()
                + "\nCambio: " + Montos.formato(venta.getCambio());
        if (configuracion.Terminal.isImprimirAlVender()) {
            impresion.Impresora.imprimir(this, doc);
            JOptionPane.showMessageDialog(this, mensaje, this.title, JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        Object[] opciones = {"Imprimir", "Vista previa", "No imprimir"};
        int op = JOptionPane.showOptionDialog(this, mensaje + "\n\n¿Imprimir el comprobante?", this.title,
                JOptionPane.DEFAULT_OPTION, JOptionPane.INFORMATION_MESSAGE, null, opciones, opciones[0]);
        if (op == 0) {
            impresion.Impresora.imprimir(this, doc);
        } else if (op == 1) {
            impresion.VistaPrevia.mostrar(this, doc);
        }
    }

    private void addDetalle(Inventario inventarioActual) {
        if (inventarioActual != null && inventarioActual.getId() != 0) {
            agregar(inventarioActual, BigDecimal.ONE);
        }
    }

    private void calcularTotal() {
        BigDecimal subtotal = BigDecimal.ZERO;
        BigDecimal iva = BigDecimal.ZERO;
        BigDecimal total = BigDecimal.ZERO;
        BigDecimal descuentoTotal = BigDecimal.ZERO;
        for (int i = 0; i < jTableDetalleVenta.getRowCount(); i++) {
            double cantidad = Double.parseDouble(jTableDetalleVenta.getValueAt(i, 1).toString());
            double precio = Double.parseDouble(jTableDetalleVenta.getValueAt(i, 3).toString());
            double descuento = Double.parseDouble(jTableDetalleVenta.getValueAt(i, 2).toString());
            subtotal = subtotal.add(new BigDecimal(jTableDetalleVenta.getValueAt(i, 4).toString()));
            descuentoTotal = descuentoTotal.add(new BigDecimal(((cantidad * precio) * (descuento/100))));
        }
        lblSubTotal.setText(subtotal.setScale(2, RoundingMode.HALF_UP).toString());
        if(cboTipoVenta.getSelectedItem().toString().equals("Crédito Fiscal")){
            iva = subtotal.multiply(new BigDecimal("0.13"));
            txtIVA.setText(iva.setScale(2, RoundingMode.HALF_UP).toString());
            total = subtotal.add(iva);
            lblTotal.setText(total.setScale(2, RoundingMode.HALF_UP).toString());
            txtDescuento.setText(descuentoTotal.setScale(2, RoundingMode.HALF_UP).toString());
        } else {
            total = subtotal;
            txtIVA.setText("0.00");
            lblTotal.setText(total.setScale(2, RoundingMode.HALF_UP).toString());
            txtDescuento.setText(descuentoTotal.setScale(2, RoundingMode.HALF_UP).toString());
        }    
    }

    private void setImagen(String url) {
        File f = new File(url);
        if(f.exists() && !f.isDirectory()){
            ImageIcon imagen = new ImageIcon(url);
            ImageIcon icono = new ImageIcon(imagen.getImage().getScaledInstance(lblImagen.getWidth(), lblImagen.getHeight(), 0));
            lblImagen.setText("");
            lblImagen.setIcon(icono);
        } else {
            lblImagen.setIcon(null);
            lblImagen.setText("El producto no tiene imagen");
        }
    }
    
    /**
     * Pide un número; vuelve a preguntar si no es válido. Devuelve null si se cancela.
     */
    private BigDecimal pedirNumero(String mensaje, Object actual) {
        Object inicial = actual;
        while (true) {
            Object r = JOptionPane.showInputDialog(this, mensaje, getTitle(), JOptionPane.QUESTION_MESSAGE, null, null, inicial);
            if (r == null) {
                return null;
            }
            try {
                return new BigDecimal(r.toString().trim().replace(',', '.'));
            } catch (NumberFormatException ex) {
                JOptionPane.showMessageDialog(this, "Escriba un número válido", getTitle(), JOptionPane.WARNING_MESSAGE);
                inicial = r;
            }
        }
    }

    /** Recalcula el importe de una fila: cantidad x precio menos el descuento (%). */
    private void recalcularFila(DefaultTableModel modelo, int fila) {
        BigDecimal cantidad = new BigDecimal(modelo.getValueAt(fila, 1).toString());
        BigDecimal descuento = new BigDecimal(modelo.getValueAt(fila, 2).toString());
        BigDecimal precio = new BigDecimal(modelo.getValueAt(fila, 3).toString());
        BigDecimal importe = precio.multiply(cantidad);
        importe = importe.subtract(importe.multiply(descuento).divide(new BigDecimal(100)))
                .setScale(2, java.math.RoundingMode.HALF_UP);
        modelo.setValueAt(importe, fila, 4);
        calcularTotal();
    }

    private void cambiarCantidad(){
        int fila = jTableDetalleVenta.getSelectedRow();
        if (fila > -1) {
            DefaultTableModel modelo = (DefaultTableModel) jTableDetalleVenta.getModel();
            Inventario inv = (Inventario) modelo.getValueAt(fila, 0);
            BigDecimal existencia = inv.getStock() == null ? BigDecimal.ZERO : inv.getStock();
            while (true) {
                BigDecimal cantidad = pedirNumero("Cantidad a vender de " + inv + "\n(existencia: "
                        + existencia.stripTrailingZeros().toPlainString() + ")", modelo.getValueAt(fila, 1));
                if (cantidad == null) {
                    return;
                }
                if (cantidad.signum() <= 0) {
                    JOptionPane.showMessageDialog(this, "La cantidad debe ser mayor que cero", getTitle(), JOptionPane.WARNING_MESSAGE);
                } else if (cantidad.compareTo(existencia) > 0) {
                    JOptionPane.showMessageDialog(this, "No hay suficiente existencia de " + inv + ": hay "
                            + existencia.stripTrailingZeros().toPlainString(), getTitle(), JOptionPane.WARNING_MESSAGE);
                } else {
                    modelo.setValueAt(cantidad, fila, 1);
                    recalcularFila(modelo, fila);
                    return;
                }
            }
        }
    }
    
    private void cambiarPrecio(){
        int fila = jTableDetalleVenta.getSelectedRow();
        if (fila > -1) {
            DefaultTableModel modelo = (DefaultTableModel) jTableDetalleVenta.getModel();
            BigDecimal cantidad = new BigDecimal(modelo.getValueAt(fila, 1).toString());
            BigDecimal importe = new BigDecimal(0);
            BigDecimal descuento = new BigDecimal(modelo.getValueAt(fila, 2).toString());
            Inventario inv = (Inventario) modelo.getValueAt(fila, 0);
            JComboBox jcboDialog = new JComboBox(inv.getPrecio().toArray());
            JOptionPane.showMessageDialog(this, jcboDialog, "Selecciona el precio con el cual se vendera", JOptionPane.INFORMATION_MESSAGE);
            BigDecimal precio = ((Precio) jcboDialog.getSelectedItem()).getCantidad();
            modelo.setValueAt(precio, fila, 3);
            BigDecimal subtotal = precio.multiply(cantidad);
            descuento = descuento.divide(new BigDecimal(100));
            importe = importe.add(subtotal);
            descuento = descuento.multiply(importe);
            importe = importe.subtract(descuento).setScale(2, java.math.RoundingMode.HALF_UP);
            modelo.setValueAt(importe, fila, 4);
            jTableDetalleVenta.setModel(modelo);
            calcularTotal();
        }
    }
    
    private void cambiarDescuento(){
        int fila = jTableDetalleVenta.getSelectedRow();
        if (fila > -1) {
            DefaultTableModel modelo = (DefaultTableModel) jTableDetalleVenta.getModel();
            while (true) {
                BigDecimal descuento = pedirNumero("Descuento a otorgar en el producto (entre 0 y 100 %)",
                        modelo.getValueAt(fila, 2));
                if (descuento == null) {
                    return;
                }
                if (descuento.signum() < 0 || descuento.compareTo(new BigDecimal(100)) > 0) {
                    JOptionPane.showMessageDialog(this, "El descuento debe estar entre 0 y 100", getTitle(), JOptionPane.WARNING_MESSAGE);
                } else {
                    modelo.setValueAt(descuento, fila, 2);
                    recalcularFila(modelo, fila);
                    return;
                }
            }
        }
    }

    /**
     * This method is called from within the constructor to initialize the form.
     * WARNING: Do NOT modify this code. The content of this method is always
     * regenerated by the Form Editor.
     */
    @SuppressWarnings("unchecked")
    // <editor-fold defaultstate="collapsed" desc="Generated Code">//GEN-BEGIN:initComponents
    private void initComponents() {

        jPanel2 = new javax.swing.JPanel();
        jLabel20 = new javax.swing.JLabel();
        jLabel4 = new javax.swing.JLabel();
        lblReloj = new javax.swing.JLabel();
        txtNFactura = new javax.swing.JTextField();
        jPanel3 = new javax.swing.JPanel();
        btnBuscarProducto = new javax.swing.JButton();
        btnGuardarVenta = new javax.swing.JButton();
        btnSeleccionarPrecio = new javax.swing.JButton();
        btnCambiarCant = new javax.swing.JButton();
        btnHacerDescuento = new javax.swing.JButton();
        btnQuitarProducto = new javax.swing.JButton();
        btnBuscarCliente = new javax.swing.JButton();
        jPanel4 = new javax.swing.JPanel();
        jPanel5 = new javax.swing.JPanel();
        lblImagen = new javax.swing.JLabel();
        jSeparator1 = new javax.swing.JSeparator();
        jLabel2 = new javax.swing.JLabel();
        cboTipoVenta = new javax.swing.JComboBox<>();
        jLabel7 = new javax.swing.JLabel();
        txtCliente = new javax.swing.JTextField();
        lblProducto = new javax.swing.JLabel();
        jLabel8 = new javax.swing.JLabel();
        lblCodigo = new javax.swing.JLabel();
        jLabel9 = new javax.swing.JLabel();
        jSeparator2 = new javax.swing.JSeparator();
        jScrollPane1 = new javax.swing.JScrollPane();
        jTableDetalleVenta = new javax.swing.JTable();
        jLabel10 = new javax.swing.JLabel();
        txtEmpleado = new javax.swing.JTextField();
        jLabel11 = new javax.swing.JLabel();
        jLabel12 = new javax.swing.JLabel();
        jLabel13 = new javax.swing.JLabel();
        txtDescuento = new javax.swing.JTextField();
        txtComentarios = new javax.swing.JTextField();
        jSeparator3 = new javax.swing.JSeparator();
        lblTotal = new javax.swing.JLabel();
        jLabel14 = new javax.swing.JLabel();
        txtIVA = new javax.swing.JTextField();
        jSeparator4 = new javax.swing.JSeparator();
        lblSubTotal = new javax.swing.JLabel();
        jLabel15 = new javax.swing.JLabel();

        setClosable(true);
        setMaximizable(true);
        setTitle("Punto de Venta");
        setFrameIcon(new javax.swing.ImageIcon(getClass().getResource("/Iconos/inventario16.png"))); // NOI18N
        addInternalFrameListener(new javax.swing.event.InternalFrameListener() {
            public void internalFrameActivated(javax.swing.event.InternalFrameEvent evt) {
            }
            public void internalFrameClosed(javax.swing.event.InternalFrameEvent evt) {
            }
            public void internalFrameClosing(javax.swing.event.InternalFrameEvent evt) {
            }
            public void internalFrameDeactivated(javax.swing.event.InternalFrameEvent evt) {
            }
            public void internalFrameDeiconified(javax.swing.event.InternalFrameEvent evt) {
            }
            public void internalFrameIconified(javax.swing.event.InternalFrameEvent evt) {
            }
            public void internalFrameOpened(javax.swing.event.InternalFrameEvent evt) {
                formInternalFrameOpened(evt);
            }
        });

        jPanel2.setBackground(new java.awt.Color(0, 153, 204));
        jPanel2.setBorder(new javax.swing.border.LineBorder(new java.awt.Color(0, 0, 0), 2, true));

        jLabel20.setFont(new java.awt.Font("Tahoma", 0, 12)); // NOI18N
        jLabel20.setText("N° de Factura:");

        jLabel4.setFont(new java.awt.Font("Tahoma", 1, 14)); // NOI18N
        jLabel4.setIcon(new javax.swing.ImageIcon(getClass().getResource("/Iconos/compras16.png"))); // NOI18N
        jLabel4.setText("REGISTRRO DE VENTAS");

        lblReloj.setFont(new java.awt.Font("Tahoma", 0, 12)); // NOI18N
        lblReloj.setText("<Hora y Fecha>");

        txtNFactura.setFont(new java.awt.Font("Tahoma", 1, 12)); // NOI18N
        txtNFactura.setForeground(new java.awt.Color(0, 102, 153));
        txtNFactura.setAlignmentX(1.0F);
        txtNFactura.setAlignmentY(1.0F);
        txtNFactura.setBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(51, 51, 51)));
        txtNFactura.setMargin(new java.awt.Insets(2, 3, 2, 3));

        javax.swing.GroupLayout jPanel2Layout = new javax.swing.GroupLayout(jPanel2);
        jPanel2.setLayout(jPanel2Layout);
        jPanel2Layout.setHorizontalGroup(
            jPanel2Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel2Layout.createSequentialGroup()
                .addContainerGap()
                .addComponent(jLabel20, javax.swing.GroupLayout.PREFERRED_SIZE, 84, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addComponent(txtNFactura, javax.swing.GroupLayout.PREFERRED_SIZE, 175, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(82, 82, 82)
                .addComponent(jLabel4, javax.swing.GroupLayout.PREFERRED_SIZE, 200, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(75, 75, 75)
                .addComponent(lblReloj, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addContainerGap())
        );
        jPanel2Layout.setVerticalGroup(
            jPanel2Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel2Layout.createSequentialGroup()
                .addContainerGap()
                .addGroup(jPanel2Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(txtNFactura, javax.swing.GroupLayout.Alignment.TRAILING, javax.swing.GroupLayout.DEFAULT_SIZE, 23, Short.MAX_VALUE)
                    .addComponent(jLabel20, javax.swing.GroupLayout.Alignment.TRAILING, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                    .addGroup(jPanel2Layout.createSequentialGroup()
                        .addGap(1, 1, 1)
                        .addGroup(jPanel2Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                            .addComponent(lblReloj, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                            .addComponent(jLabel4, javax.swing.GroupLayout.DEFAULT_SIZE, 20, Short.MAX_VALUE))))
                .addContainerGap())
        );

        jPanel3.setBackground(new java.awt.Color(153, 153, 153));

        btnBuscarProducto.setFont(new java.awt.Font("Tahoma", 0, 12)); // NOI18N
        btnBuscarProducto.setIcon(new javax.swing.ImageIcon(getClass().getResource("/Iconos/search24.png"))); // NOI18N
        btnBuscarProducto.setText("Buscar");
        btnBuscarProducto.setToolTipText("Buscar Producto");
        btnBuscarProducto.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnBuscarProductoActionPerformed(evt);
            }
        });

        btnGuardarVenta.setFont(new java.awt.Font("Tahoma", 0, 12)); // NOI18N
        btnGuardarVenta.setIcon(new javax.swing.ImageIcon(getClass().getResource("/Iconos/cerrarventa24.png"))); // NOI18N
        btnGuardarVenta.setText("Guardar");
        btnGuardarVenta.setToolTipText("Cerrar Venta");
        btnGuardarVenta.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnGuardarVentaActionPerformed(evt);
            }
        });

        btnSeleccionarPrecio.setFont(new java.awt.Font("Tahoma", 0, 12)); // NOI18N
        btnSeleccionarPrecio.setIcon(new javax.swing.ImageIcon(getClass().getResource("/Iconos/numberp24.png"))); // NOI18N
        btnSeleccionarPrecio.setText("Precio");
        btnSeleccionarPrecio.setToolTipText("Cambiar el Numero de Precio");
        btnSeleccionarPrecio.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnSeleccionarPrecioActionPerformed(evt);
            }
        });

        btnCambiarCant.setFont(new java.awt.Font("Tahoma", 0, 12)); // NOI18N
        btnCambiarCant.setIcon(new javax.swing.ImageIcon(getClass().getResource("/Iconos/cantidad24.png"))); // NOI18N
        btnCambiarCant.setText("Cantidad");
        btnCambiarCant.setToolTipText("Modificar Cantidad");
        btnCambiarCant.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnCambiarCantActionPerformed(evt);
            }
        });

        btnHacerDescuento.setFont(new java.awt.Font("Tahoma", 0, 12)); // NOI18N
        btnHacerDescuento.setIcon(new javax.swing.ImageIcon(getClass().getResource("/Iconos/percent24.png"))); // NOI18N
        btnHacerDescuento.setText("Descuento");
        btnHacerDescuento.setToolTipText("Aplicar Descuento");
        btnHacerDescuento.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnHacerDescuentoActionPerformed(evt);
            }
        });

        btnQuitarProducto.setFont(new java.awt.Font("Tahoma", 0, 12)); // NOI18N
        btnQuitarProducto.setIcon(new javax.swing.ImageIcon(getClass().getResource("/Iconos/del24.png"))); // NOI18N
        btnQuitarProducto.setText("Quitar");
        btnQuitarProducto.setToolTipText("Remover Producto Seleccionado");
        btnQuitarProducto.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnQuitarProductoActionPerformed(evt);
            }
        });

        btnBuscarCliente.setFont(new java.awt.Font("Tahoma", 0, 12)); // NOI18N
        btnBuscarCliente.setIcon(new javax.swing.ImageIcon(getClass().getResource("/Iconos/client24.png"))); // NOI18N
        btnBuscarCliente.setText("Cliente");
        btnBuscarCliente.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnBuscarClienteActionPerformed(evt);
            }
        });

        javax.swing.GroupLayout jPanel3Layout = new javax.swing.GroupLayout(jPanel3);
        jPanel3.setLayout(jPanel3Layout);
        jPanel3Layout.setHorizontalGroup(
            jPanel3Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel3Layout.createSequentialGroup()
                .addGap(14, 14, 14)
                .addGroup(jPanel3Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING, false)
                    .addComponent(btnHacerDescuento, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                    .addComponent(btnBuscarProducto, javax.swing.GroupLayout.DEFAULT_SIZE, 116, Short.MAX_VALUE)
                    .addComponent(btnGuardarVenta, javax.swing.GroupLayout.DEFAULT_SIZE, 116, Short.MAX_VALUE)
                    .addComponent(btnSeleccionarPrecio, javax.swing.GroupLayout.DEFAULT_SIZE, 116, Short.MAX_VALUE)
                    .addComponent(btnCambiarCant, javax.swing.GroupLayout.DEFAULT_SIZE, 116, Short.MAX_VALUE)
                    .addComponent(btnQuitarProducto, javax.swing.GroupLayout.DEFAULT_SIZE, 116, Short.MAX_VALUE)
                    .addComponent(btnBuscarCliente, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
                .addGap(14, 14, 14))
        );

        jPanel3Layout.linkSize(javax.swing.SwingConstants.HORIZONTAL, new java.awt.Component[] {btnBuscarProducto, btnCambiarCant, btnGuardarVenta, btnQuitarProducto, btnSeleccionarPrecio});

        jPanel3Layout.setVerticalGroup(
            jPanel3Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel3Layout.createSequentialGroup()
                .addContainerGap(25, Short.MAX_VALUE)
                .addComponent(btnBuscarProducto, javax.swing.GroupLayout.DEFAULT_SIZE, 47, Short.MAX_VALUE)
                .addGap(20, 20, 20)
                .addComponent(btnGuardarVenta, javax.swing.GroupLayout.DEFAULT_SIZE, 47, Short.MAX_VALUE)
                .addGap(20, 20, 20)
                .addComponent(btnSeleccionarPrecio, javax.swing.GroupLayout.DEFAULT_SIZE, 47, Short.MAX_VALUE)
                .addGap(20, 20, 20)
                .addComponent(btnCambiarCant, javax.swing.GroupLayout.DEFAULT_SIZE, 47, Short.MAX_VALUE)
                .addGap(20, 20, 20)
                .addComponent(btnQuitarProducto, javax.swing.GroupLayout.DEFAULT_SIZE, 47, Short.MAX_VALUE)
                .addGap(20, 20, 20)
                .addComponent(btnHacerDescuento, javax.swing.GroupLayout.DEFAULT_SIZE, 47, Short.MAX_VALUE)
                .addGap(20, 20, 20)
                .addComponent(btnBuscarCliente, javax.swing.GroupLayout.DEFAULT_SIZE, 47, Short.MAX_VALUE)
                .addGap(43, 43, 43))
        );

        jPanel5.setBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(153, 153, 153)));

        lblImagen.setHorizontalAlignment(javax.swing.SwingConstants.CENTER);
        lblImagen.setText("Selecciona un producto");
        lblImagen.setToolTipText("Imagen del Producto");

        javax.swing.GroupLayout jPanel5Layout = new javax.swing.GroupLayout(jPanel5);
        jPanel5.setLayout(jPanel5Layout);
        jPanel5Layout.setHorizontalGroup(
            jPanel5Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel5Layout.createSequentialGroup()
                .addContainerGap()
                .addComponent(lblImagen)
                .addContainerGap())
        );
        jPanel5Layout.setVerticalGroup(
            jPanel5Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel5Layout.createSequentialGroup()
                .addContainerGap()
                .addComponent(lblImagen, javax.swing.GroupLayout.PREFERRED_SIZE, 84, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addContainerGap())
        );

        jLabel2.setText("Documento:");

        cboTipoVenta.setFont(new java.awt.Font("Tahoma", 0, 12)); // NOI18N
        cboTipoVenta.setModel(new javax.swing.DefaultComboBoxModel<>(new String[] { "Ticket", "Factura", "Crédito Fiscal" }));
        cboTipoVenta.addItemListener(new java.awt.event.ItemListener() {
            public void itemStateChanged(java.awt.event.ItemEvent evt) {
                cboTipoVentaItemStateChanged(evt);
            }
        });

        jLabel7.setText("Cliente:");

        txtCliente.setEditable(false);
        txtCliente.setFont(new java.awt.Font("Tahoma", 0, 12)); // NOI18N
        txtCliente.setText("-");
        txtCliente.addMouseListener(new java.awt.event.MouseAdapter() {
            public void mouseClicked(java.awt.event.MouseEvent evt) {
                txtClienteMouseClicked(evt);
            }
        });
        txtCliente.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                txtClienteActionPerformed(evt);
            }
        });

        lblProducto.setFont(new java.awt.Font("Tahoma", 0, 12)); // NOI18N
        lblProducto.setForeground(new java.awt.Color(0, 102, 255));
        lblProducto.setText("<Producto>");

        jLabel8.setFont(new java.awt.Font("Tahoma", 0, 12)); // NOI18N
        jLabel8.setText("Descripcion: ");

        lblCodigo.setFont(new java.awt.Font("Tahoma", 0, 12)); // NOI18N
        lblCodigo.setForeground(new java.awt.Color(0, 102, 255));
        lblCodigo.setText("<codigo>");

        jLabel9.setFont(new java.awt.Font("Tahoma", 0, 12)); // NOI18N
        jLabel9.setText("Código");

        jTableDetalleVenta.setFont(new java.awt.Font("Lucida Sans", 1, 20)); // NOI18N
        jTableDetalleVenta.setModel(new javax.swing.table.DefaultTableModel(
            new Object [][] {
                {null, null, null, null, null}
            },
            new String [] {
                "Descripcion", "Cant", "Desc", "PrecioU", "Importe"
            }
        ));
        jTableDetalleVenta.setGridColor(new java.awt.Color(102, 153, 255));
        jTableDetalleVenta.setSelectionBackground(new java.awt.Color(102, 102, 102));
        jTableDetalleVenta.addMouseListener(new java.awt.event.MouseAdapter() {
            public void mouseClicked(java.awt.event.MouseEvent evt) {
                jTableDetalleVentaMouseClicked(evt);
            }
            public void mouseEntered(java.awt.event.MouseEvent evt) {
                jTableDetalleVentaMouseEntered(evt);
            }
        });
        jScrollPane1.setViewportView(jTableDetalleVenta);

        jLabel10.setText("Empleado:");

        txtEmpleado.setEditable(false);
        txtEmpleado.setFont(new java.awt.Font("Tahoma", 0, 12)); // NOI18N
        txtEmpleado.setText("-");
        txtEmpleado.setEnabled(false);

        jLabel11.setFont(new java.awt.Font("Tahoma", 1, 12)); // NOI18N
        jLabel11.setText("I.V.A:");

        jLabel12.setFont(new java.awt.Font("Tahoma", 1, 24)); // NOI18N
        jLabel12.setForeground(new java.awt.Color(0, 102, 153));
        jLabel12.setText("Total:");

        jLabel13.setText("Comentarios:");

        txtDescuento.setFont(new java.awt.Font("Tahoma", 1, 12)); // NOI18N
        txtDescuento.setText("0.00");
        txtDescuento.setToolTipText("Total Descontado");
        txtDescuento.setEnabled(false);

        txtComentarios.setFont(new java.awt.Font("Tahoma", 0, 12)); // NOI18N

        lblTotal.setFont(new java.awt.Font("Tahoma", 0, 24)); // NOI18N
        lblTotal.setText("0.00");

        jLabel14.setFont(new java.awt.Font("Tahoma", 1, 12)); // NOI18N
        jLabel14.setText("Descuento:");

        txtIVA.setFont(new java.awt.Font("Tahoma", 1, 12)); // NOI18N
        txtIVA.setText("0.00");
        txtIVA.setToolTipText("Total Descontado");
        txtIVA.setEnabled(false);

        jSeparator4.setOrientation(javax.swing.SwingConstants.VERTICAL);

        lblSubTotal.setFont(new java.awt.Font("Tahoma", 0, 24)); // NOI18N
        lblSubTotal.setText("0.00");

        jLabel15.setFont(new java.awt.Font("Tahoma", 1, 24)); // NOI18N
        jLabel15.setForeground(new java.awt.Color(0, 102, 153));
        jLabel15.setText("Subtotal:");

        javax.swing.GroupLayout jPanel4Layout = new javax.swing.GroupLayout(jPanel4);
        jPanel4.setLayout(jPanel4Layout);
        jPanel4Layout.setHorizontalGroup(
            jPanel4Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, jPanel4Layout.createSequentialGroup()
                .addContainerGap(147, Short.MAX_VALUE)
                .addComponent(jLabel15)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)
                .addComponent(lblSubTotal, javax.swing.GroupLayout.PREFERRED_SIZE, 180, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(18, 18, 18)
                .addComponent(jLabel12)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)
                .addComponent(lblTotal, javax.swing.GroupLayout.PREFERRED_SIZE, 180, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addContainerGap())
            .addGroup(jPanel4Layout.createSequentialGroup()
                .addContainerGap()
                .addGroup(jPanel4Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addGroup(jPanel4Layout.createSequentialGroup()
                        .addComponent(jPanel5, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                        .addGroup(jPanel4Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                            .addGroup(jPanel4Layout.createSequentialGroup()
                                .addGroup(jPanel4Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING, false)
                                    .addComponent(jLabel2, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                                    .addComponent(jLabel7, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
                                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)
                                .addGroup(jPanel4Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                                    .addGroup(jPanel4Layout.createSequentialGroup()
                                        .addComponent(cboTipoVenta, javax.swing.GroupLayout.PREFERRED_SIZE, 144, javax.swing.GroupLayout.PREFERRED_SIZE)
                                        .addContainerGap(javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
                                    .addGroup(jPanel4Layout.createSequentialGroup()
                                        .addComponent(txtCliente)
                                        .addGap(12, 12, 12))))
                            .addGroup(jPanel4Layout.createSequentialGroup()
                                .addGroup(jPanel4Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                                    .addGroup(jPanel4Layout.createSequentialGroup()
                                        .addComponent(jLabel9, javax.swing.GroupLayout.PREFERRED_SIZE, 50, javax.swing.GroupLayout.PREFERRED_SIZE)
                                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)
                                        .addComponent(lblCodigo, javax.swing.GroupLayout.PREFERRED_SIZE, 82, javax.swing.GroupLayout.PREFERRED_SIZE)
                                        .addGap(34, 34, 34)
                                        .addComponent(jLabel8)
                                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                                        .addComponent(lblProducto, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
                                    .addComponent(jSeparator2))
                                .addGap(12, 12, 12))
                            .addGroup(jPanel4Layout.createSequentialGroup()
                                .addComponent(jSeparator1)
                                .addContainerGap())))
                    .addGroup(jPanel4Layout.createSequentialGroup()
                        .addGroup(jPanel4Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                            .addComponent(jSeparator3)
                            .addComponent(jScrollPane1)
                            .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, jPanel4Layout.createSequentialGroup()
                                .addGroup(jPanel4Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING, false)
                                    .addComponent(jLabel10, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                                    .addComponent(jLabel13, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
                                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                                .addGroup(jPanel4Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                                    .addComponent(txtComentarios)
                                    .addComponent(txtEmpleado))
                                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)
                                .addComponent(jSeparator4, javax.swing.GroupLayout.PREFERRED_SIZE, 13, javax.swing.GroupLayout.PREFERRED_SIZE)
                                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                                .addGroup(jPanel4Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.TRAILING)
                                    .addComponent(jLabel14)
                                    .addComponent(jLabel11))
                                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)
                                .addGroup(jPanel4Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING, false)
                                    .addComponent(txtIVA, javax.swing.GroupLayout.DEFAULT_SIZE, 123, Short.MAX_VALUE)
                                    .addComponent(txtDescuento))))
                        .addGap(12, 12, 12))))
        );
        jPanel4Layout.setVerticalGroup(
            jPanel4Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel4Layout.createSequentialGroup()
                .addGroup(jPanel4Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(jPanel5, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addGroup(jPanel4Layout.createSequentialGroup()
                        .addComponent(jSeparator1, javax.swing.GroupLayout.PREFERRED_SIZE, 10, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                        .addGroup(jPanel4Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                            .addComponent(jLabel2)
                            .addComponent(cboTipoVenta, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE))
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                        .addGroup(jPanel4Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                            .addComponent(jLabel7)
                            .addComponent(txtCliente, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE))
                        .addGap(7, 7, 7)
                        .addComponent(jSeparator2, javax.swing.GroupLayout.PREFERRED_SIZE, 10, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addGap(1, 1, 1)
                        .addGroup(jPanel4Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                            .addComponent(jLabel9)
                            .addComponent(lblCodigo)
                            .addComponent(lblProducto)
                            .addComponent(jLabel8))))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)
                .addComponent(jScrollPane1, javax.swing.GroupLayout.DEFAULT_SIZE, 283, Short.MAX_VALUE)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)
                .addGroup(jPanel4Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, jPanel4Layout.createSequentialGroup()
                        .addGroup(jPanel4Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.TRAILING)
                            .addGroup(jPanel4Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                                .addComponent(txtEmpleado, javax.swing.GroupLayout.PREFERRED_SIZE, 24, javax.swing.GroupLayout.PREFERRED_SIZE)
                                .addComponent(jLabel10, javax.swing.GroupLayout.PREFERRED_SIZE, 20, javax.swing.GroupLayout.PREFERRED_SIZE))
                            .addGroup(jPanel4Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                                .addComponent(txtDescuento, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                                .addComponent(jLabel14, javax.swing.GroupLayout.PREFERRED_SIZE, 23, javax.swing.GroupLayout.PREFERRED_SIZE)))
                        .addGap(7, 7, 7)
                        .addGroup(jPanel4Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING, false)
                            .addGroup(jPanel4Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                                .addComponent(txtComentarios)
                                .addComponent(jLabel11, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                                .addComponent(txtIVA, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE))
                            .addComponent(jLabel13, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)))
                    .addComponent(jSeparator4, javax.swing.GroupLayout.Alignment.TRAILING, javax.swing.GroupLayout.PREFERRED_SIZE, 54, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(6, 6, 6)
                .addComponent(jSeparator3, javax.swing.GroupLayout.PREFERRED_SIZE, 10, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addGroup(jPanel4Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addGroup(jPanel4Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING, false)
                        .addComponent(jLabel12, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                        .addComponent(lblTotal))
                    .addGroup(jPanel4Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING, false)
                        .addComponent(jLabel15, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                        .addComponent(lblSubTotal)))
                .addContainerGap())
        );

        javax.swing.GroupLayout layout = new javax.swing.GroupLayout(getContentPane());
        getContentPane().setLayout(layout);
        layout.setHorizontalGroup(
            layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addComponent(jPanel2, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
            .addGroup(layout.createSequentialGroup()
                .addComponent(jPanel3, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addComponent(jPanel4, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
        );
        layout.setVerticalGroup(
            layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(layout.createSequentialGroup()
                .addComponent(jPanel2, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addGroup(layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(jPanel3, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                    .addComponent(jPanel4, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
                .addGap(0, 0, 0))
        );

        pack();
    }// </editor-fold>//GEN-END:initComponents

    private void btnBuscarProductoActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnBuscarProductoActionPerformed
        buscarProducto();
    }//GEN-LAST:event_btnBuscarProductoActionPerformed

    private void btnSeleccionarPrecioActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnSeleccionarPrecioActionPerformed
        // TODO add your handling code here:
        cambiarPrecio();
    }//GEN-LAST:event_btnSeleccionarPrecioActionPerformed

    private void btnGuardarVentaActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnGuardarVentaActionPerformed
        if (jTableDetalleVenta.getRowCount() == 0) {
            JOptionPane.showMessageDialog(this, "Agrega productos primero",
                    new Gestionar().Leer("Empresa", "nombre"), JOptionPane.WARNING_MESSAGE);
            return;
        }
        int tipo = tipoDocumento();
        if (tipo == 3) {
            if (clienteActual.esConsumidorFinal()) {
                JOptionPane.showMessageDialog(this, "El Crédito Fiscal se emite a un cliente con NRC: elige el cliente",
                        new Gestionar().Leer("Empresa", "nombre"), JOptionPane.WARNING_MESSAGE);
                elegirCliente();
                if (clienteActual.esConsumidorFinal()) {
                    return;
                }
            }
            if (!completarDatosFiscales()) {
                return;
            }
        }
        if (tipo != 1 && txtNFactura.getText().isBlank()) {
            JOptionPane.showMessageDialog(this,
                    "Escribe el número de " + cboTipoVenta.getSelectedItem() + " impreso en el talonario",
                    new Gestionar().Leer("Empresa", "nombre"), JOptionPane.WARNING_MESSAGE);
            txtNFactura.requestFocus();
            return;
        }
        Frame f = JOptionPane.getFrameForComponent(this);
        frmPagoVenta frm = new frmPagoVenta(f, true);
        Venta venta = new Venta();
        venta.setCliente(clienteActual);
        venta.setTipo(new Tipo_Venta(tipo));
        venta.setEmpleado(frmMenu.usuarioActual.getEmpleado());
        venta.setObservacion(txtComentarios.getText());
        venta.setFecha(new Date());
        venta.setTotal(new BigDecimal(lblTotal.getText()));
        venta.setLetras(new Validaciones().Convertir(lblTotal.getText(), true));
        venta.setSubtotal(new BigDecimal(lblSubTotal.getText()));
        venta.setIva(new BigDecimal(txtIVA.getText()));
        List<DetalleVenta> detalles = new ArrayList<>();
        for (int i = 0; i < jTableDetalleVenta.getRowCount(); i++) {
            DetalleVenta detalle = new DetalleVenta();
            Inventario extraer = (Inventario) jTableDetalleVenta.getValueAt(i, 0);
            detalle.setInventario(extraer);
            detalle.setCantidad(new BigDecimal(jTableDetalleVenta.getValueAt(i, 1).toString()));
            detalle.setDescuento(Integer.parseInt(jTableDetalleVenta.getValueAt(i, 2).toString()));
            detalle.setPrecio(new BigDecimal(jTableDetalleVenta.getValueAt(i, 3).toString()));
            detalle.setImporte(new BigDecimal(jTableDetalleVenta.getValueAt(i, 4).toString()));
            detalles.add(detalle);
        }
        venta.setDetalle(detalles);
        // El ticket vacío lo numera la base al guardar.
        venta.setNFactura(tipo == 1 ? "" : txtNFactura.getText().trim());
        frm.setVentaActual(venta);
        frm.setLocationRelativeTo(null);
        frm.setVisible(true);
        frm.dispose();
        if (!frm.isAceptado() || frm.getVentaActual().getCambio() == null
                || frm.getVentaActual().getCambio().compareTo(BigDecimal.ZERO) < 0) {
            return;
        }
        venta.setCambio(frm.getVentaActual().getCambio());
        if (controlador.Registrar(venta)) {
            Validaciones.reiniciarJTable(jTableDetalleVenta);
            txtComentarios.setText("");
            calcularTotal();
            lblImagen.setIcon(null);
            lblImagen.setText("Selecciona un producto");
            lblCodigo.setText("");
            consumidorFinal();
            prepararNumero();
            imprimirComprobante(venta);
            enfocarCodigo();
        }
    }//GEN-LAST:event_btnGuardarVentaActionPerformed

    private void jTableDetalleVentaMouseClicked(java.awt.event.MouseEvent evt) {//GEN-FIRST:event_jTableDetalleVentaMouseClicked
        // TODO add your handling code here:
        int fila = jTableDetalleVenta.getSelectedRow();
        if (fila > -1) {
            Inventario inv = (Inventario) jTableDetalleVenta.getValueAt(fila, 0);
            if(inv.getImagen().getId() == 0){
                setImagen("");
            } else {
                setImagen(inv.getImagen().getUrl());
            }
            lblProducto.setText(inv.getArticulo().toString());
            lblCodigo.setText(inv.getCodigoInterno());
            int columna = jTableDetalleVenta.getSelectedColumn();
            if (jTableDetalleVenta.getValueAt(fila, columna) instanceof JButton) {
                int respuesta = JOptionPane.showConfirmDialog(this, "¿Estas seguro de eliminar estos datos?", new Gestionar().Leer("Empresa", "nombre"),
                        JOptionPane.YES_NO_OPTION);
                if (respuesta == JOptionPane.YES_OPTION) {
                    DefaultTableModel modelo = (DefaultTableModel) jTableDetalleVenta.getModel();
                    modelo.removeRow(fila);
                    jTableDetalleVenta.setModel(modelo);
                    calcularTotal();
                }
            } else if(columna == 1){
                cambiarCantidad();
            } else if(columna == 2){
                cambiarDescuento();
            } else if(columna == 3){
                cambiarPrecio();
            }
        } else {
            JOptionPane.showMessageDialog(this,
                    "Selecciona primero",
                    new Gestionar().Leer("Empresa", "nombre"),
                    JOptionPane.WARNING_MESSAGE);
        }
    }//GEN-LAST:event_jTableDetalleVentaMouseClicked

    private void btnCambiarCantActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnCambiarCantActionPerformed
        // TODO add your handling code here:
        cambiarCantidad();
    }//GEN-LAST:event_btnCambiarCantActionPerformed

    private void btnHacerDescuentoActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnHacerDescuentoActionPerformed
        // TODO add your handling code here:
        cambiarDescuento();
    }//GEN-LAST:event_btnHacerDescuentoActionPerformed

    private void btnBuscarClienteActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnBuscarClienteActionPerformed
        elegirCliente();
    }//GEN-LAST:event_btnBuscarClienteActionPerformed

    private void formInternalFrameOpened(javax.swing.event.InternalFrameEvent evt) {//GEN-FIRST:event_formInternalFrameOpened
        // Sin caja abierta no se puede vender: se ofrece abrirla al entrar.
        javax.swing.SwingUtilities.invokeLater(() -> {
            if (new controlador.Caja_controlador(this).TurnoAbierto() == null) {
                int op = JOptionPane.showConfirmDialog(this, "La caja está cerrada y no se puede vender.\n¿Desea abrirla ahora?",
                        this.title, JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE);
                if (op == JOptionPane.YES_OPTION) {
                    frmIniciarCaja dialog = new frmIniciarCaja(JOptionPane.getFrameForComponent(this), true);
                    dialog.setVisible(true);
                    dialog.dispose();
                }
            }
        });
    }//GEN-LAST:event_formInternalFrameOpened

    private void txtClienteMouseClicked(java.awt.event.MouseEvent evt) {//GEN-FIRST:event_txtClienteMouseClicked
        elegirCliente();
    }//GEN-LAST:event_txtClienteMouseClicked

    private void cboTipoVentaItemStateChanged(java.awt.event.ItemEvent evt) {//GEN-FIRST:event_cboTipoVentaItemStateChanged
        if (evt.getStateChange() != java.awt.event.ItemEvent.SELECTED) {
            return;
        }
        prepararNumero();
        calcularTotal();
    }//GEN-LAST:event_cboTipoVentaItemStateChanged

    private void txtClienteActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_txtClienteActionPerformed
        elegirCliente();
    }//GEN-LAST:event_txtClienteActionPerformed

    private void btnQuitarProductoActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnQuitarProductoActionPerformed
        int[] filas = jTableDetalleVenta.getSelectedRows();
        if (filas.length == 0) {
            JOptionPane.showMessageDialog(this,
                    "Seleccione en la tabla el producto que desea quitar",
                    new Gestionar().Leer("Empresa", "nombre"),
                    JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        if (jTableDetalleVenta.isEditing()) {
            jTableDetalleVenta.getCellEditor().stopCellEditing();
        }
        javax.swing.table.DefaultTableModel modelo = (javax.swing.table.DefaultTableModel) jTableDetalleVenta.getModel();
        // De la última a la primera para no desplazar los índices pendientes.
        for (int i = filas.length - 1; i >= 0; i--) {
            modelo.removeRow(jTableDetalleVenta.convertRowIndexToModel(filas[i]));
        }
        calcularTotal();
        lblImagen.setIcon(null);
        lblImagen.setText("Selecciona un producto");
    }//GEN-LAST:event_btnQuitarProductoActionPerformed

    private void jTableDetalleVentaMouseEntered(java.awt.event.MouseEvent evt) {//GEN-FIRST:event_jTableDetalleVentaMouseEntered
        // TODO add your handling code here:
    }//GEN-LAST:event_jTableDetalleVentaMouseEntered


    // Variables declaration - do not modify//GEN-BEGIN:variables
    private javax.swing.JButton btnBuscarCliente;
    private javax.swing.JButton btnBuscarProducto;
    private javax.swing.JButton btnCambiarCant;
    private javax.swing.JButton btnGuardarVenta;
    private javax.swing.JButton btnHacerDescuento;
    private javax.swing.JButton btnQuitarProducto;
    private javax.swing.JButton btnSeleccionarPrecio;
    private javax.swing.JComboBox<String> cboTipoVenta;
    private javax.swing.JLabel jLabel10;
    private javax.swing.JLabel jLabel11;
    private javax.swing.JLabel jLabel12;
    private javax.swing.JLabel jLabel13;
    private javax.swing.JLabel jLabel14;
    private javax.swing.JLabel jLabel15;
    private javax.swing.JLabel jLabel2;
    private javax.swing.JLabel jLabel20;
    private javax.swing.JLabel jLabel4;
    private javax.swing.JLabel jLabel7;
    private javax.swing.JLabel jLabel8;
    private javax.swing.JLabel jLabel9;
    private javax.swing.JPanel jPanel2;
    private javax.swing.JPanel jPanel3;
    private javax.swing.JPanel jPanel4;
    private javax.swing.JPanel jPanel5;
    private javax.swing.JScrollPane jScrollPane1;
    private javax.swing.JSeparator jSeparator1;
    private javax.swing.JSeparator jSeparator2;
    private javax.swing.JSeparator jSeparator3;
    private javax.swing.JSeparator jSeparator4;
    private javax.swing.JTable jTableDetalleVenta;
    private javax.swing.JLabel lblCodigo;
    private javax.swing.JLabel lblImagen;
    private javax.swing.JLabel lblProducto;
    private javax.swing.JLabel lblReloj;
    private javax.swing.JLabel lblSubTotal;
    private javax.swing.JLabel lblTotal;
    private javax.swing.JTextField txtCliente;
    private javax.swing.JTextField txtComentarios;
    private javax.swing.JTextField txtDescuento;
    private javax.swing.JTextField txtEmpleado;
    private javax.swing.JTextField txtIVA;
    private javax.swing.JTextField txtNFactura;
    // End of variables declaration//GEN-END:variables
}
