/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package Vista;

import configuracion.Gestionar;
import java.awt.BorderLayout;
import java.awt.Font;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.RowFilter;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableRowSorter;
import modelo.Compra_modelo;

/**
 * Consulta de compras: filtro por fechas, estado y texto; detalle de los
 * productos de una compra y anulación (devuelve la mercadería al proveedor).
 *
 *
 * @author Gerard
 */
public class frmConsultarCompras extends javax.swing.JInternalFrame {

    /**
     * Creates new form frmConsultarCompras
     */
    public frmConsultarCompras() {
        initComponents();
        setTitle("Consulta de compras");
        btnDetalle.setToolTipText("Muestra los productos de la compra seleccionada");
        btnAnular.setText("Anular Compra");
        btnAnular.setToolTipText("Anula la compra seleccionada y retira sus productos de las existencias");
        txtBusqueda.setToolTipText("Factura, proveedor o usuario");
        jtVentas.setRowHeight(22);
        jtVentas.setSelectionMode(javax.swing.ListSelectionModel.SINGLE_SELECTION);
        jtVentas.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mouseClicked(java.awt.event.MouseEvent e) {
                if (e.getClickCount() == 2) verDetalle();
            }
        });
        txtBusqueda.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            @Override public void insertUpdate(javax.swing.event.DocumentEvent e) { filtrar(); }
            @Override public void removeUpdate(javax.swing.event.DocumentEvent e) { filtrar(); }
            @Override public void changedUpdate(javax.swing.event.DocumentEvent e) { filtrar(); }
        });
        Calendar c = Calendar.getInstance();
        c.add(Calendar.MONTH, -1);
        jdcInicio.setDate(c.getTime());
        jdcFinal.setDate(new Date());
        listo = true;
        cargar();
    }

    private boolean listo = false;
    private List<Object[]> compras = new ArrayList<>();
    /** Fila de "compras" que corresponde a cada fila del modelo de la tabla. */
    private final List<Object[]> visibles = new ArrayList<>();
    private static final SimpleDateFormat FECHA = new SimpleDateFormat("dd/MM/yyyy hh:mm a");

    private void cargar() {
        compras = new Compra_modelo().Listar();
        mostrar();
    }

    private static Date dia(Date d, int sumar) {
        Calendar c = Calendar.getInstance();
        c.setTime(d);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        c.add(Calendar.DAY_OF_MONTH, sumar);
        return c.getTime();
    }

    private void mostrar() {
        if (!listo) return;
        Date desde = jdcInicio.getDate() == null ? null : dia(jdcInicio.getDate(), 0);
        Date hasta = jdcFinal.getDate() == null ? null : dia(jdcFinal.getDate(), 1);
        int estado = cboEstado.getSelectedIndex(); // 0 todos, 1 vigentes, 2 anuladas
        DefaultTableModel m = new DefaultTableModel(new String[]{"Fecha", "N° Factura", "Proveedor", "Usuario",
            "Productos", "Total", "Estado"}, 0) {
            @Override
            public boolean isCellEditable(int f, int c) { return false; }
            @Override
            public Class<?> getColumnClass(int c) {
                return c == 4 ? Integer.class : c == 5 ? BigDecimal.class : String.class;
            }
        };
        visibles.clear();
        for (Object[] c : compras) {
            Timestamp f = (Timestamp) c[2];
            boolean activa = (Boolean) c[6];
            if (desde != null && f.before(desde)) continue;
            if (hasta != null && !f.before(hasta)) continue;
            if ((estado == 1 && !activa) || (estado == 2 && activa)) continue;
            visibles.add(c);
            m.addRow(new Object[]{FECHA.format(f), c[1], c[3], c[4], c[7], c[5], activa ? "Vigente" : "Anulada"});
        }
        jtVentas.setModel(m);
        jtVentas.setRowSorter(new TableRowSorter<>(m));
        jtVentas.getColumnModel().getColumn(0).setPreferredWidth(140);
        jtVentas.getColumnModel().getColumn(2).setPreferredWidth(200);
        filtrar();
    }

    @SuppressWarnings("unchecked")
    private void filtrar() {
        if (!(jtVentas.getRowSorter() instanceof TableRowSorter)) return;
        String t = txtBusqueda.getText().trim();
        ((TableRowSorter<DefaultTableModel>) jtVentas.getRowSorter()).setRowFilter(t.isEmpty() ? null
                : RowFilter.regexFilter("(?iu)" + java.util.regex.Pattern.quote(t), 1, 2, 3));
    }

    private Object[] seleccionada() {
        int fila = jtVentas.getSelectedRow();
        if (fila < 0) {
            JOptionPane.showMessageDialog(this, "Seleccione una compra de la lista",
                    new Gestionar().Leer("Empresa", "nombre"), JOptionPane.WARNING_MESSAGE);
            return null;
        }
        return visibles.get(jtVentas.convertRowIndexToModel(fila));
    }

    private void verDetalle() {
        Object[] c = seleccionada();
        if (c == null) return;
        DefaultTableModel m = new DefaultTableModel(new String[]{"Código", "Producto", "Unidad", "Cantidad",
            "Costo unitario", "Importe"}, 0) {
            @Override
            public boolean isCellEditable(int f, int col) { return false; }
            @Override
            public Class<?> getColumnClass(int col) { return col >= 3 ? BigDecimal.class : String.class; }
        };
        new Compra_modelo().Detalle((Long) c[0]).forEach(m::addRow);
        JTable tabla = new JTable(m);
        tabla.setRowHeight(22);
        tabla.getColumnModel().getColumn(1).setPreferredWidth(240);
        boolean activa = (Boolean) c[6];
        String encabezado = "<html><b>Factura:</b> " + c[1] + " &nbsp; <b>Proveedor:</b> " + c[3]
                + "<br><b>Fecha:</b> " + FECHA.format((Timestamp) c[2]) + " &nbsp; <b>Registró:</b> " + c[4]
                + "<br><b>Total:</b> $" + c[5] + " &nbsp; <b>Estado:</b> " + (activa ? "Vigente" : "Anulada")
                + (activa || c[8] == null ? "" : " (" + c[8] + ")") + "</html>";
        JLabel cabecera = new JLabel(encabezado);
        cabecera.setFont(cabecera.getFont().deriveFont(Font.PLAIN, 13f));
        cabecera.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        JDialog d = new JDialog(JOptionPane.getFrameForComponent(this), "Detalle de compra " + c[1], true);
        JPanel p = new JPanel(new BorderLayout());
        p.add(cabecera, BorderLayout.NORTH);
        p.add(new JScrollPane(tabla), BorderLayout.CENTER);
        d.setContentPane(p);
        d.setSize(720, 380);
        d.setLocationRelativeTo(this);
        d.setVisible(true);
    }

    private void anular() {
        Object[] c = seleccionada();
        if (c == null) return;
        String empresa = new Gestionar().Leer("Empresa", "nombre");
        if (!(Boolean) c[6]) {
            JOptionPane.showMessageDialog(this, "La compra " + c[1] + " ya está anulada", empresa,
                    JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        String motivo = JOptionPane.showInputDialog(this, "Se anulará la factura " + c[1] + " de " + c[3]
                + " por $" + c[5] + ".\nSus productos se retirarán de las existencias.\n\nMotivo de la anulación:",
                "Anular compra", JOptionPane.WARNING_MESSAGE);
        if (motivo == null) return;
        if (motivo.trim().isEmpty()) {
            JOptionPane.showMessageDialog(this, "Escriba el motivo de la anulación", empresa, JOptionPane.WARNING_MESSAGE);
            return;
        }
        int empleado = frmMenu.usuarioActual.getEmpleado().getId();
        if (new Compra_modelo().Anular(this, (Long) c[0], empleado, motivo.trim())) {
            JOptionPane.showMessageDialog(this, "Compra anulada", empresa, JOptionPane.INFORMATION_MESSAGE);
            cargar();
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
        btnDetalle = new javax.swing.JButton();
        btnAnular = new javax.swing.JButton();
        jPanel1 = new javax.swing.JPanel();
        jLabel1 = new javax.swing.JLabel();
        jdcInicio = new com.toedter.calendar.JDateChooser();
        jLabel2 = new javax.swing.JLabel();
        jdcFinal = new com.toedter.calendar.JDateChooser();
        jLabel3 = new javax.swing.JLabel();
        txtBusqueda = new javax.swing.JTextField();
        jLabel4 = new javax.swing.JLabel();
        cboEstado = new javax.swing.JComboBox<>();
        jSeparator1 = new javax.swing.JSeparator();
        jScrollPane1 = new javax.swing.JScrollPane();
        jtVentas = new javax.swing.JTable();

        setClosable(true);
        setMaximizable(true);

        jPanel2.setBackground(new java.awt.Color(153, 153, 153));

        btnDetalle.setIcon(new javax.swing.ImageIcon(getClass().getResource("/Iconos/show32.png"))); // NOI18N
        btnDetalle.setText("Mostrar Detalles");
        btnDetalle.setToolTipText("Seleccionar una Venta");
        btnDetalle.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnDetalleActionPerformed(evt);
            }
        });

        btnAnular.setIcon(new javax.swing.ImageIcon(getClass().getResource("/Iconos/cancel32.png"))); // NOI18N
        btnAnular.setText("Anular Venta");
        btnAnular.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnAnularActionPerformed(evt);
            }
        });

        javax.swing.GroupLayout jPanel2Layout = new javax.swing.GroupLayout(jPanel2);
        jPanel2.setLayout(jPanel2Layout);
        jPanel2Layout.setHorizontalGroup(
            jPanel2Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel2Layout.createSequentialGroup()
                .addContainerGap(139, Short.MAX_VALUE)
                .addComponent(btnDetalle)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED, 146, Short.MAX_VALUE)
                .addComponent(btnAnular)
                .addContainerGap(139, Short.MAX_VALUE))
        );
        jPanel2Layout.setVerticalGroup(
            jPanel2Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel2Layout.createSequentialGroup()
                .addContainerGap()
                .addGroup(jPanel2Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(btnAnular, javax.swing.GroupLayout.PREFERRED_SIZE, 41, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(btnDetalle, javax.swing.GroupLayout.PREFERRED_SIZE, 41, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addContainerGap(15, Short.MAX_VALUE))
        );

        jLabel1.setFont(new java.awt.Font("Tahoma", 0, 12)); // NOI18N
        jLabel1.setIcon(new javax.swing.ImageIcon(getClass().getResource("/Iconos/fecha16.png"))); // NOI18N
        jLabel1.setText("Fecha Inicial:");

        jdcInicio.setDateFormatString("dd-MM-yyyy");
        jdcInicio.addPropertyChangeListener(new java.beans.PropertyChangeListener() {
            public void propertyChange(java.beans.PropertyChangeEvent evt) {
                jdcInicioPropertyChange(evt);
            }
        });

        jLabel2.setFont(new java.awt.Font("Tahoma", 0, 12)); // NOI18N
        jLabel2.setIcon(new javax.swing.ImageIcon(getClass().getResource("/Iconos/fecha16.png"))); // NOI18N
        jLabel2.setText("Fecha Final:");

        jdcFinal.setDateFormatString("dd-MM-yyyy");
        jdcFinal.addPropertyChangeListener(new java.beans.PropertyChangeListener() {
            public void propertyChange(java.beans.PropertyChangeEvent evt) {
                jdcFinalPropertyChange(evt);
            }
        });

        jLabel3.setFont(new java.awt.Font("Tahoma", 0, 12)); // NOI18N
        jLabel3.setIcon(new javax.swing.ImageIcon(getClass().getResource("/Iconos/search16.png"))); // NOI18N
        jLabel3.setText("Buscar:");

        txtBusqueda.setFont(new java.awt.Font("Tahoma", 0, 14)); // NOI18N

        jLabel4.setFont(new java.awt.Font("Tahoma", 0, 12)); // NOI18N
        jLabel4.setIcon(new javax.swing.ImageIcon(getClass().getResource("/Iconos/status16.png"))); // NOI18N
        jLabel4.setText("Estado");

        cboEstado.setModel(new javax.swing.DefaultComboBoxModel<>(new String[] { "Todos", "Vigente", "Anulada" }));
        cboEstado.addItemListener(new java.awt.event.ItemListener() {
            public void itemStateChanged(java.awt.event.ItemEvent evt) {
                cboEstadoItemStateChanged(evt);
            }
        });

        jtVentas.setFont(new java.awt.Font("Trebuchet MS", 0, 14)); // NOI18N
        jtVentas.setModel(new javax.swing.table.DefaultTableModel(
            new Object [][] {
                {null, null, null, null, null, null}
            },
            new String [] {
                "Fecha", "Proveedor", "Usuario", "Estado", "Total", "# de Comprobante"
            }
        ));
        jScrollPane1.setViewportView(jtVentas);

        javax.swing.GroupLayout jPanel1Layout = new javax.swing.GroupLayout(jPanel1);
        jPanel1.setLayout(jPanel1Layout);
        jPanel1Layout.setHorizontalGroup(
            jPanel1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel1Layout.createSequentialGroup()
                .addGap(12, 12, 12)
                .addGroup(jPanel1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addGroup(jPanel1Layout.createSequentialGroup()
                        .addGroup(jPanel1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                            .addGroup(jPanel1Layout.createSequentialGroup()
                                .addComponent(jLabel3)
                                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)
                                .addComponent(txtBusqueda))
                            .addGroup(jPanel1Layout.createSequentialGroup()
                                .addGroup(jPanel1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                                    .addComponent(jLabel1)
                                    .addComponent(jLabel4))
                                .addGap(18, 18, 18)
                                .addGroup(jPanel1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING, false)
                                    .addComponent(jdcInicio, javax.swing.GroupLayout.DEFAULT_SIZE, 152, Short.MAX_VALUE)
                                    .addComponent(cboEstado, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
                                .addGap(34, 34, 34)
                                .addComponent(jLabel2)
                                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                                .addComponent(jdcFinal, javax.swing.GroupLayout.PREFERRED_SIZE, 152, javax.swing.GroupLayout.PREFERRED_SIZE)
                                .addGap(0, 0, Short.MAX_VALUE)))
                        .addGap(10, 10, 10))
                    .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, jPanel1Layout.createSequentialGroup()
                        .addGroup(jPanel1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.TRAILING)
                            .addComponent(jScrollPane1, javax.swing.GroupLayout.Alignment.LEADING, javax.swing.GroupLayout.DEFAULT_SIZE, 678, Short.MAX_VALUE)
                            .addComponent(jSeparator1))
                        .addGap(12, 12, 12))))
        );
        jPanel1Layout.setVerticalGroup(
            jPanel1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel1Layout.createSequentialGroup()
                .addContainerGap()
                .addGroup(jPanel1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(jLabel1, javax.swing.GroupLayout.PREFERRED_SIZE, 20, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addGroup(jPanel1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING, false)
                        .addComponent(jdcInicio, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                        .addComponent(jLabel2, javax.swing.GroupLayout.Alignment.TRAILING, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
                    .addComponent(jdcFinal, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGroup(jPanel1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addGroup(jPanel1Layout.createSequentialGroup()
                        .addGap(9, 9, 9)
                        .addComponent(jLabel4))
                    .addGroup(jPanel1Layout.createSequentialGroup()
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                        .addComponent(cboEstado, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addGroup(jPanel1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(jLabel3)
                    .addComponent(txtBusqueda, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addComponent(jSeparator1, javax.swing.GroupLayout.PREFERRED_SIZE, 10, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addComponent(jScrollPane1, javax.swing.GroupLayout.DEFAULT_SIZE, 225, Short.MAX_VALUE)
                .addGap(15, 15, 15))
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
                .addComponent(jPanel1, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
        );

        pack();
    }// </editor-fold>//GEN-END:initComponents

    private void btnDetalleActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnDetalleActionPerformed
        verDetalle();
    }//GEN-LAST:event_btnDetalleActionPerformed

    private void btnAnularActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnAnularActionPerformed
        anular();
    }//GEN-LAST:event_btnAnularActionPerformed

    private void jdcInicioPropertyChange(java.beans.PropertyChangeEvent evt) {//GEN-FIRST:event_jdcInicioPropertyChange
        if ("date".equals(evt.getPropertyName())) mostrar();
    }//GEN-LAST:event_jdcInicioPropertyChange

    private void jdcFinalPropertyChange(java.beans.PropertyChangeEvent evt) {//GEN-FIRST:event_jdcFinalPropertyChange
        if ("date".equals(evt.getPropertyName())) mostrar();
    }//GEN-LAST:event_jdcFinalPropertyChange

    private void cboEstadoItemStateChanged(java.awt.event.ItemEvent evt) {//GEN-FIRST:event_cboEstadoItemStateChanged
        if (evt.getStateChange() == java.awt.event.ItemEvent.SELECTED) mostrar();
    }//GEN-LAST:event_cboEstadoItemStateChanged


    // Variables declaration - do not modify//GEN-BEGIN:variables
    private javax.swing.JButton btnAnular;
    private javax.swing.JButton btnDetalle;
    private javax.swing.JComboBox<String> cboEstado;
    private javax.swing.JLabel jLabel1;
    private javax.swing.JLabel jLabel2;
    private javax.swing.JLabel jLabel3;
    private javax.swing.JLabel jLabel4;
    private javax.swing.JPanel jPanel1;
    private javax.swing.JPanel jPanel2;
    private javax.swing.JScrollPane jScrollPane1;
    private javax.swing.JSeparator jSeparator1;
    private com.toedter.calendar.JDateChooser jdcFinal;
    private com.toedter.calendar.JDateChooser jdcInicio;
    private javax.swing.JTable jtVentas;
    private javax.swing.JTextField txtBusqueda;
    // End of variables declaration//GEN-END:variables
}
