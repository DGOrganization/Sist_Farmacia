/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package Vista;

import configuracion.Gestionar;
import entidades.Venta;
import java.awt.Color;
import java.math.BigDecimal;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/**
 *
 * @author Gerard
 */
public class frmPagoVenta extends javax.swing.JDialog {
    private Venta ventaActual;
    
    /**
     * Creates new form frmPagoVenta
     * @param parent
     * @param modal
     */
    public frmPagoVenta(java.awt.Frame parent, boolean modal) {
        super(parent, modal);
        initComponents();
        ventaActual = new Venta();
        changeText();
        new Validaciones().validarSoloDecimales(txtPago);
        // Teclado: se escribe lo que entrega el cliente y Enter (o F12) cobra; Esc cancela.
        getRootPane().setDefaultButton(btnAceptar);
        Atajos.tecla(getRootPane(), "F12", () -> { if (btnAceptar.isEnabled()) btnAceptar.doClick(); });
        Atajos.escapeCierra(this, () -> lblSalirMouseClicked(null));
        // El campo con formato usa Enter y Esc para confirmar o deshacer lo escrito: aquí cobran o cancelan.
        Atajos.teclaEn(txtPago, "ENTER", () -> { if (btnAceptar.isEnabled()) btnAceptar.doClick(); });
        Atajos.teclaEn(txtPago, "ESCAPE", () -> lblSalirMouseClicked(null));
        txtPago.setToolTipText("Efectivo que entrega el cliente · Enter o F12: cobrar · Esc: cancelar");
        crearBotonesRapidos();
    }

    // ------------------------------------------------------------------ cobro rápido

    /** Botones de monto: exacto, siguiente dólar entero y billetes comunes (F1 a F7). */
    private final java.util.List<javax.swing.JButton> botonesRapidos = new java.util.ArrayList<>();
    private static final int[] BILLETES = {5, 10, 20, 50, 100};

    private void crearBotonesRapidos() {
        javax.swing.JPanel panel = new javax.swing.JPanel(new java.awt.GridLayout(1, 0, 6, 0));
        panel.setName("pnlCobroRapido");
        panel.setBorder(javax.swing.BorderFactory.createCompoundBorder(
                javax.swing.BorderFactory.createTitledBorder("Cobro rápido: el cliente entrega..."),
                javax.swing.BorderFactory.createEmptyBorder(2, 6, 6, 6)));
        for (int i = 0; i < 2 + BILLETES.length; i++) {
            javax.swing.JButton b = new javax.swing.JButton();
            b.setName("btnRapido" + (i + 1));
            b.setFocusable(false);
            b.setMargin(new java.awt.Insets(6, 4, 6, 4));
            b.setFont(b.getFont().deriveFont(java.awt.Font.BOLD, 13f));
            b.addActionListener(e -> {
                txtPago.setText(((javax.swing.JButton) e.getSource()).getClientProperty("monto").toString());
                txtPago.requestFocusInWindow();
            });
            int n = i + 1;
            Atajos.tecla(getRootPane(), "F" + n, () -> { if (b.isEnabled() && b.isVisible()) b.doClick(); });
            botonesRapidos.add(b);
            panel.add(b);
        }
        java.awt.Container original = getContentPane();
        javax.swing.JPanel nuevo = new javax.swing.JPanel(new java.awt.BorderLayout());
        setContentPane(nuevo);
        nuevo.add(original, java.awt.BorderLayout.CENTER);
        nuevo.add(panel, java.awt.BorderLayout.SOUTH);
        pack();
    }

    /** Pone los montos según el total: los billetes menores al total quedan deshabilitados. */
    private void prepararBotonesRapidos(BigDecimal total) {
        if (total == null || botonesRapidos.isEmpty()) {
            return;
        }
        total = total.setScale(2, java.math.RoundingMode.HALF_UP);
        BigDecimal entero = total.setScale(0, java.math.RoundingMode.CEILING);
        configurar(botonesRapidos.get(0), "Exacto", total, true);
        // Siguiente dólar entero (solo si el total tiene centavos y no coincide con un billete).
        boolean conCentavos = entero.compareTo(total) != 0;
        boolean esBillete = false;
        for (int b : BILLETES) {
            esBillete |= entero.compareTo(BigDecimal.valueOf(b)) == 0;
        }
        configurar(botonesRapidos.get(1), null, entero.setScale(2), conCentavos && !esBillete);
        for (int i = 0; i < BILLETES.length; i++) {
            BigDecimal monto = BigDecimal.valueOf(BILLETES[i]).setScale(2);
            javax.swing.JButton b = botonesRapidos.get(i + 2);
            configurar(b, null, monto, true);
            b.setEnabled(monto.compareTo(total) >= 0);
        }
        // Los botones ya tienen su texto (dos líneas): se ajusta el tamaño para que no tapen "Registrar".
        pack();
    }

    private void configurar(javax.swing.JButton b, String texto, BigDecimal monto, boolean visible) {
        int n = botonesRapidos.indexOf(b) + 1;
        String etiqueta = texto != null ? texto : "$" + monto.stripTrailingZeros().toPlainString();
        b.setText("<html><center>" + etiqueta + "<br><small>F" + n + "</small></center></html>");
        b.setToolTipText(etiqueta + (texto != null ? " (" + Montos.formato(monto) + ")" : "") + " · F" + n);
        b.putClientProperty("monto", monto.toPlainString());
        b.setVisible(visible);
        b.setEnabled(true);
    }
    
    private void CalcularCambio(){
        BigDecimal pago = BigDecimal.ZERO;
        BigDecimal total = new BigDecimal(lblTotal.getText());
        BigDecimal cambio = BigDecimal.ZERO;
        try{
            if (txtPago.getText().isEmpty() == false) {
                pago = new BigDecimal(txtPago.getText());
                cambio = pago.subtract(total).setScale(2, java.math.RoundingMode.HALF_UP);
            }
        }catch (Exception ex){
            System.err.println("Error : " + ex.getMessage());
        }
        lblCambio.setText(cambio.toString());
        if(cambio.compareTo(BigDecimal.ZERO) < 0){
            lblCambio.setForeground(Estilo.peligro());
            btnAceptar.setEnabled(false);
        } else {
            lblCambio.setForeground(Estilo.exito());
            lblLetrasC.setText(new Validaciones().Convertir(lblCambio.getText(), true));
            ventaActual.setCambio(cambio);
            btnAceptar.setEnabled(true);
        }
        
    }
    
    private void changeText(){
        txtPago.getDocument().addDocumentListener(new DocumentListener(){
            @Override
            public void insertUpdate(DocumentEvent de) {
                CalcularCambio();
            }
            @Override
            public void removeUpdate(DocumentEvent de) {
                CalcularCambio();
            }

            @Override
            public void changedUpdate(DocumentEvent de) {
                CalcularCambio();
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

        jSeparator6 = new javax.swing.JSeparator();
        jSeparator7 = new javax.swing.JSeparator();
        jScrollPane1 = new javax.swing.JScrollPane();
        jTree1 = new javax.swing.JTree();
        jPanel1 = new javax.swing.JPanel();
        jLabel2 = new javax.swing.JLabel();
        jLabel3 = new javax.swing.JLabel();
        lblTotal = new javax.swing.JLabel();
        lblLetrasT = new javax.swing.JLabel();
        jLabel7 = new javax.swing.JLabel();
        lblCambio = new javax.swing.JLabel();
        jSeparator2 = new javax.swing.JSeparator();
        btnAceptar = new javax.swing.JButton();
        jSeparator3 = new javax.swing.JSeparator();
        jSeparator4 = new javax.swing.JSeparator();
        jSeparator5 = new javax.swing.JSeparator();
        lblLetrasC = new javax.swing.JLabel();
        jSeparator8 = new javax.swing.JSeparator();
        jPanel3 = new javax.swing.JPanel();
        jLabel1 = new javax.swing.JLabel();
        lblSalir = new javax.swing.JLabel();
        txtPago = new javax.swing.JFormattedTextField();

        jScrollPane1.setViewportView(jTree1);

        setDefaultCloseOperation(javax.swing.WindowConstants.DISPOSE_ON_CLOSE);
        setTitle(new Gestionar().Leer("Empresa", "nombre"));
        setUndecorated(true);
        setResizable(false);
        addWindowListener(new java.awt.event.WindowAdapter() {
            public void windowOpened(java.awt.event.WindowEvent evt) {
                formWindowOpened(evt);
            }
        });

        jPanel1.setBorder(new javax.swing.border.LineBorder(new java.awt.Color(102, 102, 102), 2, true));

        jLabel2.setFont(new java.awt.Font("Tahoma", 1, 12)); // NOI18N
        jLabel2.setText("Paga:");

        jLabel3.setFont(new java.awt.Font("Tahoma", 0, 14)); // NOI18N
        jLabel3.setForeground(new java.awt.Color(0, 102, 153));
        jLabel3.setHorizontalAlignment(javax.swing.SwingConstants.CENTER);
        jLabel3.setText("Monto a Pagar");

        lblTotal.setFont(new java.awt.Font("Tahoma", 1, 30)); // NOI18N
        lblTotal.setForeground(new java.awt.Color(0, 51, 153));
        lblTotal.setHorizontalAlignment(javax.swing.SwingConstants.CENTER);
        lblTotal.setText("jLabel4");

        lblLetrasT.setFont(new java.awt.Font("Tahoma", 0, 14)); // NOI18N
        lblLetrasT.setForeground(new java.awt.Color(0, 102, 153));
        lblLetrasT.setHorizontalAlignment(javax.swing.SwingConstants.CENTER);
        lblLetrasT.setText("lblEnletras");

        jLabel7.setFont(new java.awt.Font("Tahoma", 0, 14)); // NOI18N
        jLabel7.setForeground(new java.awt.Color(0, 153, 102));
        jLabel7.setHorizontalAlignment(javax.swing.SwingConstants.CENTER);
        jLabel7.setText("Cambio que recibe el Cliente");

        lblCambio.setFont(new java.awt.Font("Tahoma", 1, 30)); // NOI18N
        lblCambio.setForeground(new java.awt.Color(0, 153, 102));
        lblCambio.setHorizontalAlignment(javax.swing.SwingConstants.CENTER);
        lblCambio.setText("jLabel8");

        btnAceptar.setFont(new java.awt.Font("Trebuchet MS", 1, 12)); // NOI18N
        btnAceptar.setIcon(new javax.swing.ImageIcon(getClass().getResource("/Iconos/okay16.png"))); // NOI18N
        btnAceptar.setText("Registrar");
        btnAceptar.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnAceptarActionPerformed(evt);
            }
        });

        lblLetrasC.setFont(new java.awt.Font("Tahoma", 0, 14)); // NOI18N
        lblLetrasC.setForeground(new java.awt.Color(0, 153, 102));
        lblLetrasC.setHorizontalAlignment(javax.swing.SwingConstants.CENTER);
        lblLetrasC.setText("lblEnletras");

        jPanel3.setBackground(new java.awt.Color(204, 204, 204));

        jLabel1.setBackground(new java.awt.Color(153, 153, 153));
        jLabel1.setFont(new java.awt.Font("Tahoma", 1, 14)); // NOI18N
        jLabel1.setForeground(new java.awt.Color(0, 102, 153));
        jLabel1.setHorizontalAlignment(javax.swing.SwingConstants.CENTER);
        jLabel1.setText("DATOS DEL PAGO");

        javax.swing.GroupLayout jPanel3Layout = new javax.swing.GroupLayout(jPanel3);
        jPanel3.setLayout(jPanel3Layout);
        jPanel3Layout.setHorizontalGroup(
            jPanel3Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel3Layout.createSequentialGroup()
                .addGap(167, 167, 167)
                .addComponent(jLabel1, javax.swing.GroupLayout.PREFERRED_SIZE, 161, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addContainerGap(javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
        );
        jPanel3Layout.setVerticalGroup(
            jPanel3Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel3Layout.createSequentialGroup()
                .addContainerGap(javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addComponent(jLabel1)
                .addContainerGap(javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
        );

        lblSalir.setFont(new java.awt.Font("Tahoma", 0, 12)); // NOI18N
        lblSalir.setIcon(new javax.swing.ImageIcon(getClass().getResource("/Iconos/close16.png"))); // NOI18N
        lblSalir.setText("Salir");
        lblSalir.setToolTipText("Salir");
        lblSalir.setCursor(new java.awt.Cursor(java.awt.Cursor.HAND_CURSOR));
        lblSalir.addMouseListener(new java.awt.event.MouseAdapter() {
            public void mouseClicked(java.awt.event.MouseEvent evt) {
                lblSalirMouseClicked(evt);
            }
        });

        txtPago.setFormatterFactory(new javax.swing.text.DefaultFormatterFactory(new javax.swing.text.NumberFormatter(new java.text.DecimalFormat("#0.00"))));
        txtPago.setFont(new java.awt.Font("Tahoma", 0, 14)); // NOI18N

        javax.swing.GroupLayout jPanel1Layout = new javax.swing.GroupLayout(jPanel1);
        jPanel1.setLayout(jPanel1Layout);
        jPanel1Layout.setHorizontalGroup(
            jPanel1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addComponent(jSeparator4, javax.swing.GroupLayout.Alignment.TRAILING)
            .addComponent(jPanel3, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
            .addGroup(jPanel1Layout.createSequentialGroup()
                .addGroup(jPanel1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addGroup(jPanel1Layout.createSequentialGroup()
                        .addGap(12, 12, 12)
                        .addGroup(jPanel1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                            .addComponent(lblCambio, javax.swing.GroupLayout.Alignment.TRAILING, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                            .addComponent(jSeparator2, javax.swing.GroupLayout.Alignment.TRAILING)
                            .addComponent(jSeparator3, javax.swing.GroupLayout.Alignment.TRAILING)
                            .addComponent(jLabel3, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                            .addComponent(jSeparator5)
                            .addComponent(lblLetrasT, javax.swing.GroupLayout.Alignment.TRAILING, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                            .addComponent(lblLetrasC, javax.swing.GroupLayout.Alignment.TRAILING, javax.swing.GroupLayout.DEFAULT_SIZE, 477, Short.MAX_VALUE)
                            .addComponent(jSeparator8)
                            .addComponent(jLabel7, javax.swing.GroupLayout.Alignment.TRAILING, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                            .addComponent(lblTotal, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)))
                    .addGroup(jPanel1Layout.createSequentialGroup()
                        .addGap(160, 160, 160)
                        .addComponent(jLabel2)
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)
                        .addComponent(txtPago, javax.swing.GroupLayout.PREFERRED_SIZE, 112, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addGap(0, 0, Short.MAX_VALUE))
                    .addGroup(jPanel1Layout.createSequentialGroup()
                        .addGap(200, 200, 200)
                        .addComponent(btnAceptar)
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                        .addComponent(lblSalir, javax.swing.GroupLayout.PREFERRED_SIZE, 55, javax.swing.GroupLayout.PREFERRED_SIZE)))
                .addContainerGap())
        );
        jPanel1Layout.setVerticalGroup(
            jPanel1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel1Layout.createSequentialGroup()
                .addComponent(jPanel3, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(1, 1, 1)
                .addComponent(jSeparator4, javax.swing.GroupLayout.PREFERRED_SIZE, 10, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addGroup(jPanel1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(jLabel2, javax.swing.GroupLayout.PREFERRED_SIZE, 28, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(txtPago, javax.swing.GroupLayout.PREFERRED_SIZE, 28, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addComponent(jSeparator8, javax.swing.GroupLayout.PREFERRED_SIZE, 10, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addComponent(jLabel3, javax.swing.GroupLayout.PREFERRED_SIZE, 17, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)
                .addComponent(jSeparator3, javax.swing.GroupLayout.PREFERRED_SIZE, 10, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(1, 1, 1)
                .addComponent(lblTotal)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addComponent(lblLetrasT)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addComponent(jSeparator5, javax.swing.GroupLayout.PREFERRED_SIZE, 10, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(1, 1, 1)
                .addComponent(jLabel7)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addComponent(lblCambio)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addComponent(lblLetrasC)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addComponent(jSeparator2, javax.swing.GroupLayout.PREFERRED_SIZE, 10, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addGroup(jPanel1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addGroup(jPanel1Layout.createSequentialGroup()
                        .addComponent(btnAceptar, javax.swing.GroupLayout.PREFERRED_SIZE, 36, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addGap(0, 1, Short.MAX_VALUE))
                    .addGroup(jPanel1Layout.createSequentialGroup()
                        .addGap(10, 10, 10)
                        .addComponent(lblSalir, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)))
                .addContainerGap())
        );

        javax.swing.GroupLayout layout = new javax.swing.GroupLayout(getContentPane());
        getContentPane().setLayout(layout);
        layout.setHorizontalGroup(
            layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addComponent(jPanel1, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
        );
        layout.setVerticalGroup(
            layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addComponent(jPanel1, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
        );

        pack();
    }// </editor-fold>//GEN-END:initComponents

    private void btnAceptarActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnAceptarActionPerformed
        aceptado = true;
        this.setVisible(false);
    }//GEN-LAST:event_btnAceptarActionPerformed

    private boolean aceptado;

    /** Verdadero solo si se pulsó Aceptar (cerrar la ventana o Salir cancela el cobro). */
    public boolean isAceptado() {
        return aceptado;
    }

    private void formWindowOpened(java.awt.event.WindowEvent evt) {//GEN-FIRST:event_formWindowOpened
        // TODO add your handling code here:        
        lblTotal.setText(ventaActual.getTotal().toString());
        lblLetrasT.setText(new Validaciones().Convertir(lblTotal.getText(), true));
        txtPago.setText(ventaActual.getTotal().toString());
        CalcularCambio();
        txtPago.requestFocusInWindow();
        txtPago.selectAll();
    }//GEN-LAST:event_formWindowOpened

    private void lblSalirMouseClicked(java.awt.event.MouseEvent evt) {//GEN-FIRST:event_lblSalirMouseClicked
        // TODO add your handling code here:
        BigDecimal cambio = BigDecimal.ZERO;
        cambio = cambio.subtract(BigDecimal.ONE);
        ventaActual.setCambio(cambio);
        this.setVisible(false);
    }//GEN-LAST:event_lblSalirMouseClicked

    /**
     * @param args the command line arguments
     */
    public static void main(String args[]) {
        /* Set the Nimbus look and feel */
        //<editor-fold defaultstate="collapsed" desc=" Look and feel setting code (optional) ">
        /* If Nimbus (introduced in Java SE 6) is not available, stay with the default look and feel.
         * For details see http://download.oracle.com/javase/tutorial/uiswing/lookandfeel/plaf.html 
         */
        try {
            for (javax.swing.UIManager.LookAndFeelInfo info : javax.swing.UIManager.getInstalledLookAndFeels()) {
                if ("Nimbus".equals(info.getName())) {
                    javax.swing.UIManager.setLookAndFeel(info.getClassName());
                    break;
                }
            }
        } catch (ClassNotFoundException | InstantiationException | IllegalAccessException | javax.swing.UnsupportedLookAndFeelException ex) {
            java.util.logging.Logger.getLogger(frmPagoVenta.class.getName()).log(java.util.logging.Level.SEVERE, null, ex);
        }
        //</editor-fold>
        
        //</editor-fold>

        /* Create and display the dialog */
        java.awt.EventQueue.invokeLater(() -> {
            frmPagoVenta dialog = new frmPagoVenta(new javax.swing.JFrame(), true);
            dialog.addWindowListener(new java.awt.event.WindowAdapter() {
                @Override
                public void windowClosing(java.awt.event.WindowEvent e) {
                    System.exit(0);
                }
            });
            dialog.setVisible(true);
        });
    }

    // Variables declaration - do not modify//GEN-BEGIN:variables
    private javax.swing.JButton btnAceptar;
    private javax.swing.JLabel jLabel1;
    private javax.swing.JLabel jLabel2;
    private javax.swing.JLabel jLabel3;
    private javax.swing.JLabel jLabel7;
    private javax.swing.JPanel jPanel1;
    private javax.swing.JPanel jPanel3;
    private javax.swing.JScrollPane jScrollPane1;
    private javax.swing.JSeparator jSeparator2;
    private javax.swing.JSeparator jSeparator3;
    private javax.swing.JSeparator jSeparator4;
    private javax.swing.JSeparator jSeparator5;
    private javax.swing.JSeparator jSeparator6;
    private javax.swing.JSeparator jSeparator7;
    private javax.swing.JSeparator jSeparator8;
    private javax.swing.JTree jTree1;
    private javax.swing.JLabel lblCambio;
    private javax.swing.JLabel lblLetrasC;
    private javax.swing.JLabel lblLetrasT;
    private javax.swing.JLabel lblSalir;
    private javax.swing.JLabel lblTotal;
    private javax.swing.JFormattedTextField txtPago;
    // End of variables declaration//GEN-END:variables

    public void setVentaActual(Venta ventaActual) {
        this.ventaActual = ventaActual;
        prepararBotonesRapidos(ventaActual.getTotal());
    }

    public Venta getVentaActual() {
        return ventaActual;
    }
}
