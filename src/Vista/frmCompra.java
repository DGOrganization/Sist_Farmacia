/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package Vista;

import configuracion.Gestionar;
import controlador.Compra_controlador;
import entidades.Compra;
import entidades.DetalleCompra;
import entidades.Inventario;
import entidades.Proveedor;
import java.awt.Frame;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JOptionPane;
import javax.swing.Timer;
import javax.swing.table.DefaultTableModel;

/**
 *
 * @author Gerard
 */
public class frmCompra extends javax.swing.JInternalFrame {
    private Proveedor prov_actual;
    private Compra_controlador controlador;
    /**
     * Creates new form frmCompras
     */
    public frmCompra() {
        initComponents();
        prov_actual = new Proveedor();
        jTableDetalleCompra.setDefaultRenderer(Object.class, new RenderizadorBoton());
        jTableDetalleCompra.setRowHeight(25);
        controlador = new Compra_controlador();
        Object[] columnas = {"Producto", "Cantidad", "Precio ($)", "Importe", "Lote", "Vence", "¿Quitar?"};
        DefaultTableModel modelo = new DefaultTableModelImpl();
        modelo.setColumnIdentifiers(columnas);
        jTableDetalleCompra.setModel(modelo);
        ActionListener updateClockAction = (ActionEvent e) -> {
            Locale local = Locale.of("es", "SV");
            SimpleDateFormat formateador = new SimpleDateFormat("dd-MM-yyyy - hh:mm:ss a", local);
            txtFecha.setText(formateador.format(new Date()).trim()); 
        };
        Timer t = new Timer(100, updateClockAction);
        t.start();
        configurarAtajos();
    }

    static final String[][] TECLAS = {
        {"F1", "Esta ayuda", "ayuda"},
        {"F2", "Buscar producto (doble clic o Enter para agregarlo; si ya está en la compra, se edita)", "producto"},
        {"F3", "Elegir proveedor", "proveedor"},
        {"F4", "Editar cantidad, costo, lote y vencimiento del producto seleccionado (o del último)", "editar"},
        {"Supr", "En la tabla: quita el producto seleccionado", "quitar"},
        {"F12", "Guardar la compra", "guardar"}
    };

    private void configurarAtajos() {
        javax.swing.JComponent raiz = getRootPane();
        Atajos.tecla(raiz, "F1", () -> Atajos.mostrarAyuda(this, getTitle(), TECLAS));
        Atajos.tecla(raiz, "F2", () -> btnBuscarProducto.doClick());
        Atajos.tecla(raiz, "F3", () -> btnSeleccionarProveedor.doClick());
        Atajos.tecla(raiz, "F4", () -> {
            int n = jTableDetalleCompra.getRowCount();
            if (n > 0) {
                int fila = jTableDetalleCompra.getSelectedRow() < 0 ? n - 1 : jTableDetalleCompra.getSelectedRow();
                jTableDetalleCompra.setRowSelectionInterval(fila, fila);
                editarLinea(fila);
            }
        });
        Atajos.tecla(raiz, "F12", () -> btnGuardar.doClick());
        Atajos.teclaEn(jTableDetalleCompra, "DELETE", this::quitarSeleccionado);
        btnBuscarProducto.setToolTipText("Buscar producto (F2)");
        btnSeleccionarProveedor.setToolTipText("Elegir proveedor (F3)");
        btnEditarProducto.setToolTipText("Editar producto (F4 o doble clic)");
        btnGuardar.setToolTipText("Guardar la compra (F12)");
        setTitle(getTitle() + "   (F1: teclas rápidas)");
    }

    private void quitarSeleccionado() {
        int fila = jTableDetalleCompra.getSelectedRow();
        if (fila < 0) {
            return;
        }
        DefaultTableModel modelo = (DefaultTableModel) jTableDetalleCompra.getModel();
        Inventario inv = (Inventario) modelo.getValueAt(fila, 0);
        if (JOptionPane.showConfirmDialog(this, "¿Quitar " + inv + " de la compra?", new Gestionar().Leer("Empresa", "nombre"),
                JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION) {
            modelo.removeRow(fila);
            lblProducto.setText("");
            lblCodigo.setText("");
            lblTotalProd.setText(String.valueOf(modelo.getRowCount()));
            calcularTotal();
        }
    }
    private void AñadirDetalle(Inventario inventarioActual) {
        DefaultTableModel modelo = (DefaultTableModel) jTableDetalleCompra.getModel();
        if (!inventarioActual.equals(new Inventario())) {
            int encontrado = -1;
            for (int i = 0; i < modelo.getRowCount(); i++) {
                Inventario comparador = (Inventario) (modelo.getValueAt(i, 0));
                if (comparador.getId() == inventarioActual.getId()) {
                    encontrado = i;
                    break;
                }
            }
            if (encontrado >= 0) {
                // Ya está en la compra: se abre su línea para corregir la cantidad.
                jTableDetalleCompra.setRowSelectionInterval(encontrado, encontrado);
                editarLinea(encontrado);
            } else {
                // Costo sugerido: el primer precio registrado (se corrige con "Editar").
                BigDecimal costo = inventarioActual.getPrecio() == null || inventarioActual.getPrecio().isEmpty()
                        ? BigDecimal.ZERO : inventarioActual.getPrecio().get(0).getCantidad();
                Object[] nuevaFila = {
                    inventarioActual,
                    BigDecimal.ONE,
                    costo,
                    costo,
                    "",
                    "",
                    new JButton("¿Quitar?")
                };
                modelo.addRow(nuevaFila);
                jTableDetalleCompra.setModel(modelo);
                int fila = modelo.getRowCount() - 1;
                jTableDetalleCompra.setRowSelectionInterval(fila, fila);
                lblProducto.setText(inventarioActual.toString());
                lblCodigo.setText(inventarioActual.getCodigoInterno());
                calcularTotal();
                editarLinea(fila);
            }
        }
    }
    /**
     * Edita cantidad y costo unitario de un producto de la compra. El costo se
     * escribe libremente; la lista ofrece como referencia los precios del producto.
     */
    private void editarLinea(int fila) {
        if (fila < 0 || fila >= jTableDetalleCompra.getRowCount()) {
            JOptionPane.showMessageDialog(this, "Seleccione en la tabla el producto a editar",
                    new Gestionar().Leer("Empresa", "nombre"), JOptionPane.WARNING_MESSAGE);
            return;
        }
        DefaultTableModel modelo = (DefaultTableModel) jTableDetalleCompra.getModel();
        Inventario inv = (Inventario) modelo.getValueAt(fila, 0);
        javax.swing.JTextField txtCantidad = new javax.swing.JTextField(modelo.getValueAt(fila, 1).toString(), 10);
        JComboBox<String> cboCosto = new JComboBox<>();
        cboCosto.setEditable(true);
        cboCosto.addItem(new BigDecimal(modelo.getValueAt(fila, 2).toString()).toPlainString());
        if (inv.getPrecio() != null) {
            inv.getPrecio().forEach(pr -> {
                String v = pr.getCantidad().toPlainString();
                if (!v.equals(cboCosto.getItemAt(0))) cboCosto.addItem(v);
            });
        }
        javax.swing.JPanel panel = new javax.swing.JPanel(new java.awt.GridLayout(0, 1, 4, 4));
        panel.add(new javax.swing.JLabel(inv.toString()));
        panel.add(new javax.swing.JLabel("Cantidad comprada:"));
        panel.add(txtCantidad);
        panel.add(new javax.swing.JLabel("Costo unitario ($):"));
        panel.add(cboCosto);
        // Lote y vencimiento (opcionales): con ellos se lleva la existencia por lote y se vende
        // primero el que vence antes.
        javax.swing.JTextField txtLote = new javax.swing.JTextField(String.valueOf(modelo.getValueAt(fila, 4)), 10);
        txtLote.setName("txtLote");
        com.toedter.calendar.JDateChooser dcVence = new com.toedter.calendar.JDateChooser();
        dcVence.setName("dcVence");
        dcVence.setDateFormatString("dd/MM/yyyy");
        java.time.LocalDate venceActual = fechaVence(modelo.getValueAt(fila, 5));
        if (venceActual != null) {
            dcVence.setDate(java.util.Date.from(venceActual.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant()));
        }
        panel.add(new javax.swing.JLabel("Lote (opcional):"));
        panel.add(txtLote);
        panel.add(new javax.swing.JLabel("Vencimiento del lote:"));
        panel.add(dcVence);
        javax.swing.SwingUtilities.invokeLater(() -> { txtCantidad.requestFocusInWindow(); txtCantidad.selectAll(); });
        while (true) {
            if (JOptionPane.showConfirmDialog(this, panel, "Editar producto de la compra", JOptionPane.OK_CANCEL_OPTION,
                    JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) {
                return;
            }
            try {
                BigDecimal cantidad = new BigDecimal(txtCantidad.getText().trim().replace(',', '.'));
                BigDecimal costo = new BigDecimal(String.valueOf(cboCosto.getEditor().getItem()).trim()
                        .replace("$", "").replace(',', '.'));
                if (cantidad.signum() <= 0 || costo.signum() < 0) throw new NumberFormatException();
                String lote = txtLote.getText().trim();
                java.time.LocalDate vence = dcVence.getDate() == null ? null
                        : dcVence.getDate().toInstant().atZone(java.time.ZoneId.systemDefault()).toLocalDate();
                if (lote.isEmpty() != (vence == null)) {
                    JOptionPane.showMessageDialog(this, "Escriba el lote y su vencimiento, o deje los dos vacíos",
                            new Gestionar().Leer("Empresa", "nombre"), JOptionPane.WARNING_MESSAGE);
                    continue;
                }
                if (vence != null && vence.isBefore(java.time.LocalDate.now())) {
                    JOptionPane.showMessageDialog(this, "El lote ya está vencido",
                            new Gestionar().Leer("Empresa", "nombre"), JOptionPane.WARNING_MESSAGE);
                    continue;
                }
                modelo.setValueAt(lote, fila, 4);
                modelo.setValueAt(vence == null ? "" : vence.format(Ui.FECHA), fila, 5);
                modelo.setValueAt(cantidad, fila, 1);
                modelo.setValueAt(costo, fila, 2);
                modelo.setValueAt(cantidad.multiply(costo).setScale(2, RoundingMode.HALF_UP), fila, 3);
                calcularTotal();
                return;
            } catch (NumberFormatException ex) {
                JOptionPane.showMessageDialog(this, "La cantidad debe ser mayor que cero y el costo un número válido",
                        new Gestionar().Leer("Empresa", "nombre"), JOptionPane.WARNING_MESSAGE);
            }
        }
    }

    /** Fecha de la columna "Vence" (texto dd/MM/yyyy) o null. */
    private static java.time.LocalDate fechaVence(Object valor) {
        String s = valor == null ? "" : valor.toString().trim();
        if (s.isEmpty()) {
            return null;
        }
        try {
            return java.time.LocalDate.parse(s, Ui.FECHA);
        } catch (java.time.format.DateTimeParseException ex) {
            return null;
        }
    }

    private void calcularTotal() {
        double subtotal = 0;
        //double iva = 0;
        double total = 0;
        for (int i = 0; i < jTableDetalleCompra.getRowCount(); i++) {
            subtotal += Double.parseDouble(jTableDetalleCompra.getValueAt(i, 3).toString());
        }
        //iva = subtotal * 0.13;
        //txtIVA.setText(new BigDecimal(iva).setScale(2, RoundingMode.HALF_UP).toString());
        total = subtotal;
        lblTotal.setText(new BigDecimal(total).setScale(2, RoundingMode.HALF_UP).toString());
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
        btnGuardar = new javax.swing.JButton();
        btnEditarProducto = new javax.swing.JButton();
        btnBuscarProducto = new javax.swing.JButton();
        btnSeleccionarProveedor = new javax.swing.JButton();
        jPanel1 = new javax.swing.JPanel();
        jLabel1 = new javax.swing.JLabel();
        jLabel2 = new javax.swing.JLabel();
        jpProducto = new javax.swing.JPanel();
        jLabel4 = new javax.swing.JLabel();
        lblProducto = new javax.swing.JLabel();
        jLabel7 = new javax.swing.JLabel();
        lblCodigo = new javax.swing.JLabel();
        jSeparator1 = new javax.swing.JSeparator();
        jSeparator2 = new javax.swing.JSeparator();
        txtFecha = new javax.swing.JFormattedTextField();
        jLabel5 = new javax.swing.JLabel();
        txtNFactura = new javax.swing.JTextField();
        txtProveedor = new javax.swing.JTextField();
        jPanel3 = new javax.swing.JPanel();
        jScrollPane2 = new javax.swing.JScrollPane();
        jTableDetalleCompra = new javax.swing.JTable();
        jLabel6 = new javax.swing.JLabel();
        lblTotalProd = new javax.swing.JLabel();
        jLabel3 = new javax.swing.JLabel();
        lblTotal = new javax.swing.JLabel();

        setClosable(true);
        setMaximizable(true);
        setTitle("Compras");

        jPanel2.setBackground(new java.awt.Color(153, 153, 153));

        btnGuardar.setFont(new java.awt.Font("Tahoma", 0, 12)); // NOI18N
        btnGuardar.setIcon(new javax.swing.ImageIcon(getClass().getResource("/Iconos/save32.png"))); // NOI18N
        btnGuardar.setText("Guardar");
        btnGuardar.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnGuardarActionPerformed(evt);
            }
        });

        btnEditarProducto.setFont(new java.awt.Font("Tahoma", 0, 12)); // NOI18N
        btnEditarProducto.setIcon(new javax.swing.ImageIcon(getClass().getResource("/Iconos/edit32.png"))); // NOI18N
        btnEditarProducto.setText("Editar");
        btnEditarProducto.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnEditarProductoActionPerformed(evt);
            }
        });

        btnBuscarProducto.setFont(new java.awt.Font("Tahoma", 0, 12)); // NOI18N
        btnBuscarProducto.setIcon(new javax.swing.ImageIcon(getClass().getResource("/Iconos/search32.png"))); // NOI18N
        btnBuscarProducto.setText("Buscar");
        btnBuscarProducto.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnBuscarProductoActionPerformed(evt);
            }
        });

        btnSeleccionarProveedor.setFont(new java.awt.Font("Tahoma", 0, 12)); // NOI18N
        btnSeleccionarProveedor.setIcon(new javax.swing.ImageIcon(getClass().getResource("/Iconos/provider24.png"))); // NOI18N
        btnSeleccionarProveedor.setText("Proveedor");
        btnSeleccionarProveedor.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnSeleccionarProveedorActionPerformed(evt);
            }
        });

        javax.swing.GroupLayout jPanel2Layout = new javax.swing.GroupLayout(jPanel2);
        jPanel2.setLayout(jPanel2Layout);
        jPanel2Layout.setHorizontalGroup(
            jPanel2Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel2Layout.createSequentialGroup()
                .addContainerGap(javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addComponent(btnGuardar)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addComponent(btnBuscarProducto)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addComponent(btnEditarProducto)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addComponent(btnSeleccionarProveedor)
                .addContainerGap(javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
        );
        jPanel2Layout.setVerticalGroup(
            jPanel2Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel2Layout.createSequentialGroup()
                .addContainerGap()
                .addGroup(jPanel2Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addGroup(jPanel2Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                        .addComponent(btnGuardar, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                        .addComponent(btnEditarProducto, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                        .addComponent(btnBuscarProducto, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
                    .addComponent(btnSeleccionarProveedor, javax.swing.GroupLayout.Alignment.TRAILING, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
                .addContainerGap())
        );

        jLabel1.setText("Fecha:");

        jLabel2.setText("Proveedor:");

        jpProducto.setBorder(javax.swing.BorderFactory.createTitledBorder("Datos de Producto"));

        jLabel4.setFont(new java.awt.Font("Tahoma", 0, 12)); // NOI18N
        jLabel4.setText("Descripcion: ");

        lblProducto.setFont(new java.awt.Font("Tahoma", 0, 14)); // NOI18N
        lblProducto.setForeground(new java.awt.Color(0, 102, 255));
        lblProducto.setText("<Producto>");

        jLabel7.setFont(new java.awt.Font("Tahoma", 0, 12)); // NOI18N
        jLabel7.setText("Código");

        lblCodigo.setFont(new java.awt.Font("Tahoma", 0, 12)); // NOI18N
        lblCodigo.setForeground(new java.awt.Color(0, 102, 255));
        lblCodigo.setText("<codigo>");

        javax.swing.GroupLayout jpProductoLayout = new javax.swing.GroupLayout(jpProducto);
        jpProducto.setLayout(jpProductoLayout);
        jpProductoLayout.setHorizontalGroup(
            jpProductoLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jpProductoLayout.createSequentialGroup()
                .addContainerGap()
                .addGroup(jpProductoLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(jSeparator1)
                    .addGroup(jpProductoLayout.createSequentialGroup()
                        .addComponent(jLabel7, javax.swing.GroupLayout.PREFERRED_SIZE, 50, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addGap(5, 5, 5)
                        .addComponent(lblCodigo, javax.swing.GroupLayout.PREFERRED_SIZE, 110, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addGap(22, 22, 22)
                        .addComponent(jLabel4)
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)
                        .addComponent(lblProducto, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)))
                .addContainerGap())
        );
        jpProductoLayout.setVerticalGroup(
            jpProductoLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jpProductoLayout.createSequentialGroup()
                .addContainerGap(javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addGroup(jpProductoLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(jLabel7)
                    .addComponent(lblCodigo)
                    .addComponent(lblProducto)
                    .addComponent(jLabel4))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)
                .addComponent(jSeparator1, javax.swing.GroupLayout.PREFERRED_SIZE, 12, javax.swing.GroupLayout.PREFERRED_SIZE))
        );

        txtFecha.setEditable(false);
        txtFecha.setFont(new java.awt.Font("Tahoma", 0, 12)); // NOI18N

        jLabel5.setText("N° de Comprobante:");

        txtNFactura.setFont(new java.awt.Font("Tahoma", 0, 14)); // NOI18N
        txtNFactura.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                txtNFacturaActionPerformed(evt);
            }
        });

        txtProveedor.setEditable(false);
        txtProveedor.setFont(new java.awt.Font("Tahoma", 0, 12)); // NOI18N
        txtProveedor.setText("-");
        txtProveedor.setToolTipText("Seleccionar un Proveedor");
        txtProveedor.addMouseListener(new java.awt.event.MouseAdapter() {
            public void mouseClicked(java.awt.event.MouseEvent evt) {
                txtProveedorMouseClicked(evt);
            }
        });
        txtProveedor.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                txtProveedorActionPerformed(evt);
            }
        });

        jTableDetalleCompra.setFont(new java.awt.Font("Trebuchet MS", 0, 17)); // NOI18N
        jTableDetalleCompra.setModel(new javax.swing.table.DefaultTableModel(
            new Object [][] {
                {null, null, null, null}
            },
            new String [] {
                "Descripcion", "Cantidad", "Precio", "Importe"
            }
        ));
        jTableDetalleCompra.addMouseListener(new java.awt.event.MouseAdapter() {
            public void mouseClicked(java.awt.event.MouseEvent evt) {
                jTableDetalleCompraMouseClicked(evt);
            }
        });
        jScrollPane2.setViewportView(jTableDetalleCompra);

        jLabel6.setFont(new java.awt.Font("Tahoma", 0, 24)); // NOI18N
        jLabel6.setText("Productos ingresados: ");

        lblTotalProd.setFont(new java.awt.Font("Tahoma", 0, 24)); // NOI18N
        lblTotalProd.setForeground(new java.awt.Color(0, 102, 255));
        lblTotalProd.setText("<Producto>");

        jLabel3.setFont(new java.awt.Font("Tahoma", 0, 24)); // NOI18N
        jLabel3.setText("Total:");

        lblTotal.setFont(new java.awt.Font("Tahoma", 0, 24)); // NOI18N
        lblTotal.setForeground(new java.awt.Color(0, 102, 255));
        lblTotal.setText("<Total>");

        javax.swing.GroupLayout jPanel3Layout = new javax.swing.GroupLayout(jPanel3);
        jPanel3.setLayout(jPanel3Layout);
        jPanel3Layout.setHorizontalGroup(
            jPanel3Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel3Layout.createSequentialGroup()
                .addContainerGap()
                .addGroup(jPanel3Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(jScrollPane2)
                    .addGroup(jPanel3Layout.createSequentialGroup()
                        .addComponent(jLabel6)
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                        .addComponent(lblTotalProd, javax.swing.GroupLayout.PREFERRED_SIZE, 205, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                        .addComponent(jLabel3)
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)
                        .addComponent(lblTotal, javax.swing.GroupLayout.PREFERRED_SIZE, 140, javax.swing.GroupLayout.PREFERRED_SIZE)))
                .addContainerGap())
        );
        jPanel3Layout.setVerticalGroup(
            jPanel3Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel3Layout.createSequentialGroup()
                .addContainerGap()
                .addComponent(jScrollPane2, javax.swing.GroupLayout.DEFAULT_SIZE, 160, Short.MAX_VALUE)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)
                .addGroup(jPanel3Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addGroup(jPanel3Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                        .addComponent(lblTotalProd, javax.swing.GroupLayout.PREFERRED_SIZE, 25, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addComponent(jLabel6, javax.swing.GroupLayout.PREFERRED_SIZE, 25, javax.swing.GroupLayout.PREFERRED_SIZE))
                    .addGroup(jPanel3Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                        .addComponent(lblTotal, javax.swing.GroupLayout.PREFERRED_SIZE, 25, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addComponent(jLabel3, javax.swing.GroupLayout.PREFERRED_SIZE, 25, javax.swing.GroupLayout.PREFERRED_SIZE)))
                .addContainerGap())
        );

        javax.swing.GroupLayout jPanel1Layout = new javax.swing.GroupLayout(jPanel1);
        jPanel1.setLayout(jPanel1Layout);
        jPanel1Layout.setHorizontalGroup(
            jPanel1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel1Layout.createSequentialGroup()
                .addGroup(jPanel1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addGroup(jPanel1Layout.createSequentialGroup()
                        .addGap(12, 12, 12)
                        .addComponent(jSeparator2))
                    .addGroup(jPanel1Layout.createSequentialGroup()
                        .addContainerGap()
                        .addGroup(jPanel1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                            .addComponent(jPanel3, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                            .addComponent(jpProducto, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                            .addGroup(jPanel1Layout.createSequentialGroup()
                                .addGap(8, 8, 8)
                                .addGroup(jPanel1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING, false)
                                    .addComponent(jLabel2, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                                    .addComponent(jLabel1, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
                                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                                .addGroup(jPanel1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                                    .addGroup(jPanel1Layout.createSequentialGroup()
                                        .addGap(0, 0, Short.MAX_VALUE)
                                        .addComponent(jLabel5)
                                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                                        .addComponent(txtNFactura, javax.swing.GroupLayout.PREFERRED_SIZE, 153, javax.swing.GroupLayout.PREFERRED_SIZE))
                                    .addGroup(jPanel1Layout.createSequentialGroup()
                                        .addComponent(txtFecha, javax.swing.GroupLayout.PREFERRED_SIZE, 163, javax.swing.GroupLayout.PREFERRED_SIZE)
                                        .addGap(0, 0, Short.MAX_VALUE))
                                    .addComponent(txtProveedor, javax.swing.GroupLayout.Alignment.TRAILING))))))
                .addContainerGap())
        );
        jPanel1Layout.setVerticalGroup(
            jPanel1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel1Layout.createSequentialGroup()
                .addContainerGap()
                .addGroup(jPanel1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addGroup(jPanel1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                        .addComponent(jLabel1)
                        .addComponent(txtFecha, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE))
                    .addGroup(jPanel1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                        .addComponent(txtNFactura, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addComponent(jLabel5)))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addGroup(jPanel1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(txtProveedor, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(jLabel2, javax.swing.GroupLayout.PREFERRED_SIZE, 16, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addComponent(jSeparator2, javax.swing.GroupLayout.PREFERRED_SIZE, 10, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addComponent(jpProducto, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addComponent(jPanel3, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addContainerGap())
        );

        javax.swing.GroupLayout layout = new javax.swing.GroupLayout(getContentPane());
        getContentPane().setLayout(layout);
        layout.setHorizontalGroup(
            layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addComponent(jPanel2, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
            .addComponent(jPanel1, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
        );
        layout.setVerticalGroup(
            layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(layout.createSequentialGroup()
                .addComponent(jPanel2, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addComponent(jPanel1, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addContainerGap())
        );

        pack();
    }// </editor-fold>//GEN-END:initComponents

    private void btnBuscarProductoActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnBuscarProductoActionPerformed
        // TODO add your handling code here:
        Frame f = JOptionPane.getFrameForComponent(this);
        frmAgregarProducto frm = new frmAgregarProducto((JFrame) f, true);
        frm.setLocationRelativeTo(null);
        frm.setVisible(true);
        if (frm.isVisible() == false) {
            if(frm.getInv_seleccion().getId() != 0){
                AñadirDetalle(frm.getInv_seleccion());
                lblTotalProd.setText(String.valueOf(jTableDetalleCompra.getRowCount()));                
            }
            frm.dispose();
        }
    }//GEN-LAST:event_btnBuscarProductoActionPerformed

    private void btnSeleccionarProveedorActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnSeleccionarProveedorActionPerformed
        // TODO add your handling code here:
        Frame f = JOptionPane.getFrameForComponent(this);
        frmAgregarProveedor frm = new frmAgregarProveedor((JFrame) f, true);
        frm.setLocationRelativeTo(null);
        frm.setVisible(true);
        if(!frm.isVisible()){
            if(frm.getProveedor_sel().getId() != 0){                
                prov_actual = frm.getProveedor_sel();
                frm.dispose();
                txtProveedor.setText(prov_actual.getNombre() + " - " + prov_actual.getRespresentante());
            }
        }
    }//GEN-LAST:event_btnSeleccionarProveedorActionPerformed

    private void jTableDetalleCompraMouseClicked(java.awt.event.MouseEvent evt) {//GEN-FIRST:event_jTableDetalleCompraMouseClicked
        int fila = jTableDetalleCompra.getSelectedRow();
        if (fila > -1) {
            DefaultTableModel modelo = (DefaultTableModel) jTableDetalleCompra.getModel();
            int columna = jTableDetalleCompra.getSelectedColumn();
            Inventario inv = (Inventario) jTableDetalleCompra.getValueAt(fila, 0);
            lblProducto.setText(inv.toString());
            lblCodigo.setText(inv.getCodigoInterno());
            if (columna == 6) {
                int respuesta = JOptionPane.showConfirmDialog(this, "¿Quitar " + inv + " de la compra?",
                        new Gestionar().Leer("Empresa", "nombre"), JOptionPane.YES_NO_OPTION);
                if (respuesta == JOptionPane.YES_OPTION) {
                    modelo.removeRow(fila);
                    lblProducto.setText("");
                    lblCodigo.setText("");
                    lblTotalProd.setText(String.valueOf(modelo.getRowCount()));
                    calcularTotal();
                }
            } else if (columna == 1 || columna == 2 || columna == 4 || columna == 5 || evt.getClickCount() == 2) {
                editarLinea(fila);
            }
        }
    }//GEN-LAST:event_jTableDetalleCompraMouseClicked

    private void btnGuardarActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnGuardarActionPerformed
        // TODO add your handling code here:
        Compra compra = new Compra();
        if(jTableDetalleCompra.getRowCount() > 0 && prov_actual.getId() > 0 && !txtNFactura.getText().isEmpty()){
            compra.setNumFactura(txtNFactura.getText());
            compra.setDescripcion("");
            compra.setTotal(new BigDecimal(lblTotal.getText()));
            compra.setEmpleado(frmMenu.usuarioActual.getEmpleado());
            compra.setProveedor(prov_actual);
            List<DetalleCompra> detalles = new ArrayList<>();
            for (int i = 0; i < jTableDetalleCompra.getRowCount(); i++) {
                DetalleCompra detalle = new DetalleCompra();
                detalle.setInventario((Inventario) jTableDetalleCompra.getValueAt(i, 0));
                detalle.setCantidad(new BigDecimal(jTableDetalleCompra.getValueAt(i, 1).toString()));
                detalle.setPrecio(new BigDecimal(jTableDetalleCompra.getValueAt(i, 2).toString()));
                detalle.setImporte(new BigDecimal(jTableDetalleCompra.getValueAt(i, 3).toString()));
                detalle.setLote(String.valueOf(jTableDetalleCompra.getValueAt(i, 4)).trim());
                detalle.setVencimiento(fechaVence(jTableDetalleCompra.getValueAt(i, 5)));
                detalles.add(detalle);
            }
            compra.setDetalle(detalles);
            if(controlador.Registrar(compra)){
                JOptionPane.showMessageDialog(this, "Compra registrada", this.title, JOptionPane.INFORMATION_MESSAGE);
                    Validaciones.reiniciarJTable(jTableDetalleCompra);
                    calcularTotal();
                    txtProveedor.setText("");
                    txtNFactura.setText("");
                    lblTotal.setText("0.00");
                    lblProducto.setText("");
                    lblCodigo.setText("");
                    lblTotalProd.setText("0");
                    prov_actual = new Proveedor();
            }
        } else if(prov_actual.getId() == 0){
            JOptionPane.showMessageDialog(this,
                    "Selecciona proveedor",
                    new Gestionar().Leer("Empresa", "nombre"),
                    JOptionPane.WARNING_MESSAGE);
        } else if(txtNFactura.getText().isEmpty()){
            JOptionPane.showMessageDialog(this,
                    "Ingresa el numero de factura entregada por el proveedor",
                    new Gestionar().Leer("Empresa", "nombre"),
                    JOptionPane.WARNING_MESSAGE);
        }else {
            JOptionPane.showMessageDialog(this,
                    "Agrega Productos primero",
                    new Gestionar().Leer("Empresa", "nombre"),
                    JOptionPane.WARNING_MESSAGE);
        }
    }//GEN-LAST:event_btnGuardarActionPerformed

    private void txtProveedorActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_txtProveedorActionPerformed
        // TODO add your handling code here:
        Frame f = JOptionPane.getFrameForComponent(this);
        frmAgregarProveedor frm = new frmAgregarProveedor((JFrame) f, true);
        frm.setVisible(true);
        if(!frm.isVisible()){
            if(!frm.getProveedor_sel().equals(new Proveedor())){                
                prov_actual = frm.getProveedor_sel();
                frm.dispose();
                txtProveedor.setText(prov_actual.getNombre() + " - " + prov_actual.getRespresentante());
            }
        }
    }//GEN-LAST:event_txtProveedorActionPerformed

    private void btnEditarProductoActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnEditarProductoActionPerformed
        editarLinea(jTableDetalleCompra.getSelectedRow());
    }//GEN-LAST:event_btnEditarProductoActionPerformed

    private void txtNFacturaActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_txtNFacturaActionPerformed
        // TODO add your handling code here:
    }//GEN-LAST:event_txtNFacturaActionPerformed

    private void txtProveedorMouseClicked(java.awt.event.MouseEvent evt) {//GEN-FIRST:event_txtProveedorMouseClicked
        // TODO add your handling code here:
        Frame f = JOptionPane.getFrameForComponent(this);
        frmAgregarProveedor frm = new frmAgregarProveedor((JFrame) f, true);
        frm.setLocationRelativeTo(null);
        frm.setVisible(true);
        if(!frm.isVisible()){
            if(frm.getProveedor_sel().getId() != 0){                
                prov_actual = frm.getProveedor_sel();
                frm.dispose();
                txtProveedor.setText(prov_actual.getNombre() + " - " + prov_actual.getRespresentante());
            }
        }
    }//GEN-LAST:event_txtProveedorMouseClicked


    // Variables declaration - do not modify//GEN-BEGIN:variables
    private javax.swing.JButton btnBuscarProducto;
    private javax.swing.JButton btnEditarProducto;
    private javax.swing.JButton btnGuardar;
    private javax.swing.JButton btnSeleccionarProveedor;
    private javax.swing.JLabel jLabel1;
    private javax.swing.JLabel jLabel2;
    private javax.swing.JLabel jLabel3;
    private javax.swing.JLabel jLabel4;
    private javax.swing.JLabel jLabel5;
    private javax.swing.JLabel jLabel6;
    private javax.swing.JLabel jLabel7;
    private javax.swing.JPanel jPanel1;
    private javax.swing.JPanel jPanel2;
    private javax.swing.JPanel jPanel3;
    private javax.swing.JScrollPane jScrollPane2;
    private javax.swing.JSeparator jSeparator1;
    private javax.swing.JSeparator jSeparator2;
    private javax.swing.JTable jTableDetalleCompra;
    private javax.swing.JPanel jpProducto;
    private javax.swing.JLabel lblCodigo;
    private javax.swing.JLabel lblProducto;
    private javax.swing.JLabel lblTotal;
    private javax.swing.JLabel lblTotalProd;
    private javax.swing.JFormattedTextField txtFecha;
    private javax.swing.JTextField txtNFactura;
    private javax.swing.JTextField txtProveedor;
    // End of variables declaration//GEN-END:variables
}
