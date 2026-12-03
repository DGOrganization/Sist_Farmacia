/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package Vista;

import configuracion.Gestionar;
import java.math.BigDecimal;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.swing.JOptionPane;
import javax.swing.table.DefaultTableModel;
import modelo.Inventario_modelo;

/**
 * Inventario inicial / conteo físico: se cargan todos los productos con su
 * existencia según el sistema, se escribe lo que realmente hay en estantes y
 * al finalizar se ajustan solo los productos cuyo conteo difiere.
 * Los productos que se dejan sin contar no se tocan.
 *
 *
 * @author Gerard
 */
public class frmInvInicial extends javax.swing.JInternalFrame {

    /**
     * Creates new form frmInvInicial
     */
    public frmInvInicial() {
        initComponents();
        setTitle(TITULO);
        jComboBox1.setModel(new javax.swing.DefaultComboBoxModel<>(new String[]{"Categoría", "Localización (bodega)"}));
        btnBuscar.setToolTipText("Busca el código escrito y pasa a contar ese producto");
        btnIniciar.setToolTipText("Carga los productos para comenzar el conteo");
        btnFinalizar.setToolTipText("Ajusta las existencias con lo contado");
        btnCancelar.setToolTipText("Descarta el conteo");
        jTextField1.setToolTipText("Escriba o escanee el código y presione Enter");
        jTextField1.addActionListener(e -> buscar());
        jTable1.setRowHeight(24);
        jTable1.setSurrendersFocusOnKeystroke(true);
        jTable1.putClientProperty("terminateEditOnFocusLost", Boolean.TRUE);
        limpiar();
    }

    private static final String TITULO = "Inventario inicial (conteo físico)";
    private static final int COL_CODIGO = 0, COL_SISTEMA = 5, COL_CONTEO = 6, COL_DIFERENCIA = 7;
    /** Código de inventario de cada fila del modelo. */
    private final List<Integer> codigos = new ArrayList<>();
    private DefaultTableModel modelo;

    private void limpiar() {
        codigos.clear();
        modelo = new DefaultTableModel(new String[]{"Código", "Producto", "Categoría", "Bodega", "Unidad",
            "Existencia", "Conteo", "Diferencia"}, 0) {
            @Override
            public boolean isCellEditable(int f, int c) { return c == COL_CONTEO; }
            @Override
            public Class<?> getColumnClass(int c) {
                return c >= COL_SISTEMA ? BigDecimal.class : String.class;
            }
            @Override
            public void setValueAt(Object v, int f, int c) {
                super.setValueAt(v, f, c);
                if (c == COL_CONTEO) {
                    BigDecimal sistema = (BigDecimal) getValueAt(f, COL_SISTEMA);
                    super.setValueAt(v == null ? null : ((BigDecimal) v).subtract(sistema), f, COL_DIFERENCIA);
                    resumen();
                }
            }
        };
        jTable1.setModel(modelo);
        jTable1.setAutoCreateRowSorter(true);
        jTable1.getColumnModel().getColumn(1).setPreferredWidth(220);
        estado(false);
        resumen();
    }

    private void estado(boolean contando) {
        btnIniciar.setEnabled(!contando);
        jComboBox1.setEnabled(!contando);
        btnBuscar.setEnabled(contando);
        jTextField1.setEnabled(contando);
        btnFinalizar.setEnabled(contando);
        btnCancelar.setEnabled(contando);
    }

    /** Lo contado hasta ahora: {codinv -> cantidad}. */
    private Map<Integer, BigDecimal> contados() {
        if (jTable1.isEditing()) jTable1.getCellEditor().stopCellEditing();
        Map<Integer, BigDecimal> m = new LinkedHashMap<>();
        for (int i = 0; i < modelo.getRowCount(); i++) {
            Object v = modelo.getValueAt(i, COL_CONTEO);
            if (v != null) m.put(codigos.get(i), (BigDecimal) v);
        }
        return m;
    }

    private int conDiferencia() {
        int n = 0;
        for (int i = 0; i < modelo.getRowCount(); i++) {
            Object d = modelo.getValueAt(i, COL_DIFERENCIA);
            if (d != null && ((BigDecimal) d).signum() != 0) n++;
        }
        return n;
    }

    private void resumen() {
        if (modelo == null || modelo.getRowCount() == 0) {
            setTitle(TITULO);
            return;
        }
        int contados = 0;
        for (int i = 0; i < modelo.getRowCount(); i++) {
            if (modelo.getValueAt(i, COL_CONTEO) != null) contados++;
        }
        setTitle(TITULO + " - contados " + contados + " de " + modelo.getRowCount()
                + ", con diferencia " + conDiferencia());
    }

    private void iniciar() {
        limpiar();
        String orden = jComboBox1.getSelectedIndex() == 1 ? "localizacion" : "categoria";
        List<Object[]> filas = new Inventario_modelo().ListarConteo(orden);
        if (filas.isEmpty()) {
            JOptionPane.showMessageDialog(this, "No hay productos en el inventario",
                    new Gestionar().Leer("Empresa", "nombre"), JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        for (Object[] f : filas) {
            codigos.add((Integer) f[0]);
            modelo.addRow(new Object[]{f[1], f[2], f[3], f[4], f[5], f[6], null, null});
        }
        estado(true);
        resumen();
        jTextField1.requestFocusInWindow();
    }

    /** Busca el código y deja la celda "Conteo" de ese producto lista para escribir. */
    private void buscar() {
        String codigo = jTextField1.getText().trim();
        if (codigo.isEmpty()) return;
        for (int i = 0; i < jTable1.getRowCount(); i++) {
            if (codigo.equalsIgnoreCase(String.valueOf(jTable1.getValueAt(i, COL_CODIGO)))) {
                jTable1.setRowSelectionInterval(i, i);
                jTable1.scrollRectToVisible(jTable1.getCellRect(i, COL_CONTEO, true));
                jTable1.editCellAt(i, COL_CONTEO);
                java.awt.Component editor = jTable1.getEditorComponent();
                if (editor != null) {
                    editor.requestFocusInWindow();
                    if (editor instanceof javax.swing.text.JTextComponent) ((javax.swing.text.JTextComponent) editor).selectAll();
                }
                jTextField1.setText("");
                return;
            }
        }
        JOptionPane.showMessageDialog(this, "No se encontró el código " + codigo,
                new Gestionar().Leer("Empresa", "nombre"), JOptionPane.WARNING_MESSAGE);
        jTextField1.selectAll();
    }

    private void finalizar() {
        Map<Integer, BigDecimal> conteo = contados();
        if (conteo.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Escriba la cantidad contada en la columna \"Conteo\" de al menos un producto",
                    new Gestionar().Leer("Empresa", "nombre"), JOptionPane.WARNING_MESSAGE);
            return;
        }
        for (BigDecimal b : conteo.values()) {
            if (b.signum() < 0) {
                JOptionPane.showMessageDialog(this, "El conteo no puede ser negativo",
                        new Gestionar().Leer("Empresa", "nombre"), JOptionPane.WARNING_MESSAGE);
                return;
            }
        }
        String motivo = (String) JOptionPane.showInputDialog(this,
                "Se contaron " + conteo.size() + " productos; " + conDiferencia() + " tienen diferencia.\n"
                + "Los productos sin contar no se modifican.\n\nMotivo del ajuste:",
                "Finalizar conteo", JOptionPane.QUESTION_MESSAGE, null, null,
                "Conteo físico " + new SimpleDateFormat("dd/MM/yyyy").format(new java.util.Date()));
        if (motivo == null) return;
        int empleado = frmMenu.usuarioActual.getEmpleado().getId();
        int n = new Inventario_modelo().RegistrarConteo(this, empleado, conteo, motivo);
        if (n >= 0) {
            JOptionPane.showMessageDialog(this, "Conteo registrado: " + n + " productos ajustados",
                    new Gestionar().Leer("Empresa", "nombre"), JOptionPane.INFORMATION_MESSAGE);
            limpiar();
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

        jPanel1 = new javax.swing.JPanel();
        jLabel1 = new javax.swing.JLabel();
        jComboBox1 = new javax.swing.JComboBox<>();
        jTextField1 = new javax.swing.JTextField();
        jLabel2 = new javax.swing.JLabel();
        jScrollPane1 = new javax.swing.JScrollPane();
        jTable1 = new javax.swing.JTable();
        jPanel2 = new javax.swing.JPanel();
        btnBuscar = new javax.swing.JButton();
        btnIniciar = new javax.swing.JButton();
        btnCancelar = new javax.swing.JButton();
        btnFinalizar = new javax.swing.JButton();

        setClosable(true);
        setMaximizable(true);

        jLabel1.setText("Ordenar por:");

        jComboBox1.setModel(new javax.swing.DefaultComboBoxModel<>(new String[] { "Categoria", "Localizacion" }));

        jLabel2.setIcon(new javax.swing.ImageIcon(getClass().getResource("/Iconos/barcode16.png"))); // NOI18N
        jLabel2.setText("Código");

        jTable1.setModel(new javax.swing.table.DefaultTableModel(
            new Object [][] {
                {null, null, null, null},
                {null, null, null, null},
                {null, null, null, null},
                {null, null, null, null}
            },
            new String [] {
                "Codigo", "Producto", "Categoria", "Stock"
            }
        ));
        jScrollPane1.setViewportView(jTable1);

        javax.swing.GroupLayout jPanel1Layout = new javax.swing.GroupLayout(jPanel1);
        jPanel1.setLayout(jPanel1Layout);
        jPanel1Layout.setHorizontalGroup(
            jPanel1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel1Layout.createSequentialGroup()
                .addContainerGap()
                .addGroup(jPanel1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(jScrollPane1, javax.swing.GroupLayout.DEFAULT_SIZE, 704, Short.MAX_VALUE)
                    .addGroup(jPanel1Layout.createSequentialGroup()
                        .addComponent(jLabel1, javax.swing.GroupLayout.PREFERRED_SIZE, 75, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                        .addComponent(jComboBox1, javax.swing.GroupLayout.PREFERRED_SIZE, 184, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                        .addComponent(jLabel2)
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                        .addComponent(jTextField1, javax.swing.GroupLayout.PREFERRED_SIZE, 175, javax.swing.GroupLayout.PREFERRED_SIZE)))
                .addContainerGap())
        );
        jPanel1Layout.setVerticalGroup(
            jPanel1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel1Layout.createSequentialGroup()
                .addContainerGap()
                .addGroup(jPanel1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(jLabel1)
                    .addComponent(jComboBox1, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(jTextField1, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(jLabel2))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)
                .addComponent(jScrollPane1, javax.swing.GroupLayout.DEFAULT_SIZE, 306, Short.MAX_VALUE)
                .addGap(15, 15, 15))
        );

        jPanel2.setBackground(new java.awt.Color(153, 153, 153));

        btnBuscar.setFont(new java.awt.Font("Tahoma", 0, 12)); // NOI18N
        btnBuscar.setIcon(new javax.swing.ImageIcon(getClass().getResource("/Iconos/search32.png"))); // NOI18N
        btnBuscar.setText("Buscar");
        btnBuscar.setToolTipText("Nuevo Producto");
        btnBuscar.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnBuscarActionPerformed(evt);
            }
        });

        btnIniciar.setFont(new java.awt.Font("Tahoma", 0, 12)); // NOI18N
        btnIniciar.setIcon(new javax.swing.ImageIcon(getClass().getResource("/Iconos/inv_inicial_init32.png"))); // NOI18N
        btnIniciar.setText("Iniciar");
        btnIniciar.setToolTipText("Editar Producto");
        btnIniciar.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnIniciarActionPerformed(evt);
            }
        });

        btnCancelar.setFont(new java.awt.Font("Tahoma", 0, 12)); // NOI18N
        btnCancelar.setIcon(new javax.swing.ImageIcon(getClass().getResource("/Iconos/cancel32.png"))); // NOI18N
        btnCancelar.setText("Cancelar");
        btnCancelar.setToolTipText("Eliminar Producto");
        btnCancelar.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnCancelarActionPerformed(evt);
            }
        });

        btnFinalizar.setFont(new java.awt.Font("Tahoma", 0, 12)); // NOI18N
        btnFinalizar.setIcon(new javax.swing.ImageIcon(getClass().getResource("/Iconos/inv_inicial32.png"))); // NOI18N
        btnFinalizar.setText("Finalizar");
        btnFinalizar.setToolTipText("Ajuste de Inventario");
        btnFinalizar.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnFinalizarActionPerformed(evt);
            }
        });

        javax.swing.GroupLayout jPanel2Layout = new javax.swing.GroupLayout(jPanel2);
        jPanel2.setLayout(jPanel2Layout);
        jPanel2Layout.setHorizontalGroup(
            jPanel2Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel2Layout.createSequentialGroup()
                .addGap(75, 75, 75)
                .addComponent(btnBuscar)
                .addGap(50, 50, 50)
                .addComponent(btnIniciar)
                .addGap(50, 50, 50)
                .addComponent(btnFinalizar)
                .addGap(50, 50, 50)
                .addComponent(btnCancelar)
                .addContainerGap(75, Short.MAX_VALUE))
        );
        jPanel2Layout.setVerticalGroup(
            jPanel2Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel2Layout.createSequentialGroup()
                .addGap(12, 12, 12)
                .addGroup(jPanel2Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(btnCancelar)
                    .addComponent(btnBuscar)
                    .addGroup(jPanel2Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.TRAILING)
                        .addComponent(btnFinalizar, javax.swing.GroupLayout.PREFERRED_SIZE, 41, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addComponent(btnIniciar)))
                .addContainerGap(javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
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
            .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, layout.createSequentialGroup()
                .addComponent(jPanel2, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addComponent(jPanel1, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addContainerGap())
        );

        pack();
    }// </editor-fold>//GEN-END:initComponents

    private void btnBuscarActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnBuscarActionPerformed
        buscar();
    }//GEN-LAST:event_btnBuscarActionPerformed

    private void btnIniciarActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnIniciarActionPerformed
        iniciar();
    }//GEN-LAST:event_btnIniciarActionPerformed

    private void btnCancelarActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnCancelarActionPerformed
        if (contados().isEmpty() || JOptionPane.showConfirmDialog(this, "¿Descartar lo contado?",
                new Gestionar().Leer("Empresa", "nombre"), JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION) {
            limpiar();
        }
    }//GEN-LAST:event_btnCancelarActionPerformed

    private void btnFinalizarActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnFinalizarActionPerformed
        finalizar();
    }//GEN-LAST:event_btnFinalizarActionPerformed


    // Variables declaration - do not modify//GEN-BEGIN:variables
    private javax.swing.JButton btnBuscar;
    private javax.swing.JButton btnCancelar;
    private javax.swing.JButton btnFinalizar;
    private javax.swing.JButton btnIniciar;
    private javax.swing.JComboBox<String> jComboBox1;
    private javax.swing.JLabel jLabel1;
    private javax.swing.JLabel jLabel2;
    private javax.swing.JPanel jPanel1;
    private javax.swing.JPanel jPanel2;
    private javax.swing.JScrollPane jScrollPane1;
    private javax.swing.JTable jTable1;
    private javax.swing.JTextField jTextField1;
    // End of variables declaration//GEN-END:variables
}
