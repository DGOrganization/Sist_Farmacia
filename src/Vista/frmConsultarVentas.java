/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package Vista;

import configuracion.Gestionar;
import controlador.Venta_controlador;
import entidades.Venta;
import java.awt.Frame;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import javax.swing.JOptionPane;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.DefaultTableModel;

/**
 *
 * @author Gerard
 */
public class frmConsultarVentas extends javax.swing.JInternalFrame {
    private List<Venta> ventaList;
    private final Venta_controlador controlador;
    
    /**
     * Creates new form frmConsultarVentas
     */
    public frmConsultarVentas() {
        initComponents();
        setTitle("Consulta de ventas");
        controlador = new Venta_controlador();
        ventaList = new ArrayList<>();
        ventaList = controlador.Obtener();
        cargarDatos(ventaList);
        changeText();
        // Botón para volver a imprimir el ticket, la factura o el crédito fiscal.
        btnReimprimir.setFont(btnAnular.getFont());
        btnReimprimir.setToolTipText("Vista previa e impresión del comprobante de la venta seleccionada");
        btnReimprimir.addActionListener(e -> reimprimir());
        jPanel2.removeAll();
        jPanel2.setLayout(new java.awt.FlowLayout(java.awt.FlowLayout.CENTER, 60, 12));
        btnDevolucion.setName("btnDevolucion");
        btnDevolucion.setFont(btnAnular.getFont());
        btnDevolucion.setToolTipText("El cliente regresa una parte de los productos de la venta seleccionada");
        java.net.URL icono = getClass().getResource("/Iconos/back24.png");
        if (icono != null) {
            btnDevolucion.setIcon(new javax.swing.ImageIcon(icono));
        }
        btnDevolucion.addActionListener(e -> devolucion());
        for (javax.swing.JButton b : new javax.swing.JButton[]{btnDetalle, btnReimprimir, btnDevolucion, btnAnular}) {
            b.setPreferredSize(new java.awt.Dimension(b.getPreferredSize().width + 10, 41));
            jPanel2.add(b);
        }
    }

    private final javax.swing.JButton btnReimprimir = new javax.swing.JButton("Reimprimir");
    private final javax.swing.JButton btnDevolucion = new javax.swing.JButton("Devolución");

    /** Devolución parcial de la venta seleccionada (frmDevolucion). */
    private void devolucion() {
        int fila = jtVentas.getSelectedRow();
        if (fila < 0) {
            JOptionPane.showMessageDialog(this, "Selecciona una venta primero",
                    new Gestionar().Leer("Empresa", "nombre"), JOptionPane.WARNING_MESSAGE);
            return;
        }
        Venta venta = (Venta) jtVentas.getValueAt(fila, 0);
        if (!venta.isEstado()) {
            JOptionPane.showMessageDialog(this, "La venta está anulada: no se puede devolver",
                    new Gestionar().Leer("Empresa", "nombre"), JOptionPane.WARNING_MESSAGE);
            return;
        }
        String documento = (venta.getTipo() == null ? "Venta" : venta.getTipo().getNombre()) + " " + venta;
        if (frmDevolucion.mostrar(this, venta.getId(), documento) != null) {
            ventaList = controlador.Obtener();
            buscarTXT();
        }
    }

    private void reimprimir() {
        int fila = jtVentas.getSelectedRow();
        if (fila < 0) {
            JOptionPane.showMessageDialog(this, "Selecciona una venta primero",
                    new Gestionar().Leer("Empresa", "nombre"), JOptionPane.WARNING_MESSAGE);
            return;
        }
        Venta venta = (Venta) jtVentas.getValueAt(fila, 0);
        impresion.VistaPrevia.mostrar(this, impresion.Comprobantes.venta(venta));
    }
    
    private void cargarDatos(List<Venta> lista){
        String[] columnas = {"N° Documento", "Tipo", "Fecha", "Cliente", "Total", "Cambio", "Empleado", "Estado"};
        Validaciones.reiniciarJTable(jtVentas);
        DefaultTableModel modelo = new DefaultTableModelImpl();
        modelo.setColumnIdentifiers(columnas);
        lista.stream().forEach((Venta datos) -> {
            Object[] nuevaFila = {
                datos,
                datos.getTipo() == null ? "" : datos.getTipo().getNombre(),
                new SimpleDateFormat("dd-MM-yyyy hh:mm:ss a").format(datos.getFecha().getTime()),
                datos.getCliente(),
                datos.getTotal(),
                datos.getCambio(),
                datos.getEmpleado(),
                datos.isEstado() ? "Vigente" : "Anulada"
            };
            switch (cboEstado.getSelectedIndex()) {
                case 0:
                    modelo.addRow(nuevaFila);
                    break;
                case 1:
                    if(datos.isEstado()){
                        modelo.addRow(nuevaFila);
                    }   
                    break;
                case 2:
                    if(!datos.isEstado()){
                        modelo.addRow(nuevaFila);
                    }   
                    break;
            }
        });
        jtVentas.setModel(modelo);
    }
    
    private void buscarTXT() {
        List<Venta> encontrado = ventaList.stream().filter(
                datos -> {
                    return datos.toString().toUpperCase().contains(txtBusqueda.getText().toUpperCase());
                }
        ).collect(Collectors.toList());

        encontrado = encontrado.stream().filter(
                datos -> {
                    if(jdcFinal.getDate() != null && jdcInicio.getDate() != null)
                        return datos.toString().toUpperCase().contains(txtBusqueda.getText().toUpperCase())
                        && datos.getFecha().after(jdcInicio.getDate())
                        && datos.getFecha().before(jdcFinal.getDate());
                    else
                        return true;
                }
        ).collect(Collectors.toList());
        cargarDatos(encontrado);
    }
    
    private void changeText(){
        txtBusqueda.getDocument().addDocumentListener(new DocumentListener(){
            @Override
            public void insertUpdate(DocumentEvent de) {
                buscarTXT();
            }
            @Override
            public void removeUpdate(DocumentEvent de) {
                buscarTXT();
            }

            @Override
            public void changedUpdate(DocumentEvent de) {
                buscarTXT();
            }
        });
    }

    /**
     * This method is called from within the constructor to initialize the form.
     * WARNING: Do NOT modify this code. The content of this method is always
     * regenerated by the Form Editor.
     */
    @SuppressWarnings("unchecked")
    // <editor-fold defaultstate="collapsed" desc="Generated Code">//GEN-BEGIN:initComponents
    private void initComponents() {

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
        jPanel2 = new javax.swing.JPanel();
        btnDetalle = new javax.swing.JButton();
        btnAnular = new javax.swing.JButton();

        setClosable(true);
        setResizable(true);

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
        jLabel3.setText("Comprobante:");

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
                {null, null, null, null, null, null, null}
            },
            new String [] {
                "N°", "Fecha", "Cliente", "Empleado", "Estado", "Cambio", "Total"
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
                                    .addComponent(jdcInicio, javax.swing.GroupLayout.DEFAULT_SIZE, 125, Short.MAX_VALUE)
                                    .addComponent(cboEstado, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
                                .addGap(31, 31, 31)
                                .addComponent(jLabel2)
                                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                                .addComponent(jdcFinal, javax.swing.GroupLayout.PREFERRED_SIZE, 124, javax.swing.GroupLayout.PREFERRED_SIZE)
                                .addGap(0, 0, Short.MAX_VALUE)))
                        .addGap(10, 10, 10))
                    .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, jPanel1Layout.createSequentialGroup()
                        .addGroup(jPanel1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.TRAILING)
                            .addComponent(jScrollPane1, javax.swing.GroupLayout.Alignment.LEADING)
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
                        .addComponent(jLabel2, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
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
                .addComponent(jScrollPane1, javax.swing.GroupLayout.PREFERRED_SIZE, 240, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(0, 11, Short.MAX_VALUE))
        );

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
                .addContainerGap(148, Short.MAX_VALUE)
                .addComponent(btnDetalle)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED, 156, Short.MAX_VALUE)
                .addComponent(btnAnular)
                .addContainerGap(147, Short.MAX_VALUE))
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
        // TODO add your handling code here:
        int fila = jtVentas.getSelectedRow();
        if(fila > -1){
            Frame frm = JOptionPane.getFrameForComponent(this);
            frmDetalleVenta frmDetalle = new frmDetalleVenta(frm, true);
            frmDetalle.setLocationRelativeTo(null);
            frmDetalle.setVenta_seleccionada(ventaList.get(ventaList.indexOf((Venta) jtVentas.getValueAt(fila, 0))));
            frmDetalle.setVisible(true);
            if(frmDetalle.isVisible() == false){
                ventaList = controlador.Obtener();
                cargarDatos(ventaList);
                frmDetalle.dispose();
            }
        } else {
            JOptionPane.showMessageDialog(this,
                    "Selecciona una venta primero",
                    new Gestionar().Leer("Empresa", "nombre"),
                    JOptionPane.WARNING_MESSAGE);
        }
    }//GEN-LAST:event_btnDetalleActionPerformed

    private void cboEstadoItemStateChanged(java.awt.event.ItemEvent evt) {//GEN-FIRST:event_cboEstadoItemStateChanged
        // TODO add your handling code here:
        buscarTXT();
    }//GEN-LAST:event_cboEstadoItemStateChanged

    private void jdcInicioPropertyChange(java.beans.PropertyChangeEvent evt) {//GEN-FIRST:event_jdcInicioPropertyChange
        // TODO add your handling code here:
        if(evt.getPropertyName().toUpperCase().equals("DATE")){
            buscarTXT();
        }
    }//GEN-LAST:event_jdcInicioPropertyChange

    private void jdcFinalPropertyChange(java.beans.PropertyChangeEvent evt) {//GEN-FIRST:event_jdcFinalPropertyChange
        // TODO add your handling code here:
        if(evt.getPropertyName().toUpperCase().equals("DATE")){
            buscarTXT();
        }
    }//GEN-LAST:event_jdcFinalPropertyChange

    private void btnAnularActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnAnularActionPerformed
        // TODO add your handling code here:
        int fila = jtVentas.getSelectedRow();
        if (fila > -1) {
            int respuesta = JOptionPane.showConfirmDialog(this, "¿Estas seguro de anular esta venta?", new Gestionar().Leer("Empresa", "nombre"),
                    JOptionPane.YES_NO_OPTION);
            if (respuesta == JOptionPane.YES_OPTION) {
                if (controlador.Anular(ventaList.get(ventaList.indexOf((Venta) jtVentas.getValueAt(fila, 0))))) {
                    ventaList = controlador.Obtener();
                    cargarDatos(ventaList);
                    JOptionPane.showMessageDialog(this,
                            "Venta anulada: los productos volvieron al inventario y la devolución quedó en el turno de caja",
                            new Gestionar().Leer("Empresa", "nombre"),
                            JOptionPane.INFORMATION_MESSAGE);
                }
            }
        } else {
            JOptionPane.showMessageDialog(this,
                    "Selecciona una venta primero",
                    new Gestionar().Leer("Empresa", "nombre"),
                    JOptionPane.WARNING_MESSAGE);
        }
    }//GEN-LAST:event_btnAnularActionPerformed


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
