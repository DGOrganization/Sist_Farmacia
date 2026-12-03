/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package Vista;

import configuracion.Gestionar;
import controlador.Categoria_controlador;
import entidades.Categoria;
import java.awt.FlowLayout;
import java.awt.Frame;
import java.util.List;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JOptionPane;
import javax.swing.table.DefaultTableModel;
import modelo.Categoria_modelo;

/**
 *
 * @author Gerard
 */
public class frmAjustarCategorias extends javax.swing.JInternalFrame {
    List<Categoria> categoriaList;
    Categoria_controlador controlador;
    /**
     * Creates new form frmAjustarCategorias
     */
    public frmAjustarCategorias() {
        initComponents();
        controlador = new Categoria_controlador();
        // Botonera: Nueva, Renombrar, Mover productos y Borrar.
        btnEditar.setText("Renombrar");
        btnEliminar.setText("Borrar");
        btnMover.setFont(btnEditar.getFont());
        btnMover.setIcon(btnEditar.getIcon());
        btnMover.setToolTipText("Pasa todos los productos de la categoría elegida a otra");
        btnMover.addActionListener(e -> moverProductos());
        jPanel2.removeAll();
        jPanel2.setLayout(new FlowLayout(FlowLayout.CENTER, 30, 8));
        jPanel2.add(btnNuevo);
        jPanel2.add(btnEditar);
        jPanel2.add(btnMover);
        jPanel2.add(btnEliminar);
        jtInventario.setRowHeight(24);
        jtInventario.setSelectionMode(javax.swing.ListSelectionModel.SINGLE_SELECTION);
        cargarDatos();
    }

    private final JButton btnMover = new JButton("Mover productos");

    /** Categorías activas y cuántos productos tiene cada una. */
    private void cargarDatos(){
        categoriaList = controlador.Obtener();
        DefaultTableModel modelo = new DefaultTableModel(new String[]{"Categoría", "Productos"}, 0) {
            @Override
            public boolean isCellEditable(int f, int c) { return false; }
            @Override
            public Class<?> getColumnClass(int c) { return c == 1 ? Integer.class : Object.class; }
        };
        new Categoria_modelo().ListarConProductos().forEach(modelo::addRow);
        jtInventario.setModel(modelo);
        jtInventario.setAutoCreateRowSorter(true);
        jtInventario.getColumnModel().getColumn(1).setMaxWidth(120);
    }

    private Categoria seleccionada() {
        int fila = jtInventario.getSelectedRow();
        if (fila < 0) {
            JOptionPane.showMessageDialog(this, "Seleccione una categoría de la lista",
                    new Gestionar().Leer("Empresa", "nombre"), JOptionPane.WARNING_MESSAGE);
            return null;
        }
        return (Categoria) jtInventario.getValueAt(fila, 0);
    }

    private int productos(Categoria c) {
        for (int i = 0; i < jtInventario.getRowCount(); i++) {
            if (jtInventario.getValueAt(i, 0).equals(c)) return (Integer) jtInventario.getValueAt(i, 1);
        }
        return 0;
    }

    private void moverProductos() {
        Categoria origen = seleccionada();
        if (origen == null) return;
        if (productos(origen) == 0) {
            JOptionPane.showMessageDialog(this, "La categoría " + origen + " no tiene productos",
                    new Gestionar().Leer("Empresa", "nombre"), JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        JComboBox<Categoria> destino = new JComboBox<>();
        for (int i = 0; i < jtInventario.getRowCount(); i++) {
            Categoria c = (Categoria) jtInventario.getValueAt(i, 0);
            if (!c.equals(origen)) destino.addItem(c);
        }
        if (destino.getItemCount() == 0) {
            JOptionPane.showMessageDialog(this, "Cree primero otra categoría de destino",
                    new Gestionar().Leer("Empresa", "nombre"), JOptionPane.WARNING_MESSAGE);
            return;
        }
        Object[] mensaje = {"Mover los " + productos(origen) + " productos de \"" + origen + "\" a:", destino};
        if (JOptionPane.showConfirmDialog(this, mensaje, "Mover productos", JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.QUESTION_MESSAGE) != JOptionPane.OK_OPTION) return;
        int n = new Categoria_modelo().MoverProductos(this, origen, (Categoria) destino.getSelectedItem());
        if (n >= 0) {
            JOptionPane.showMessageDialog(this, n + " productos movidos a " + destino.getSelectedItem(),
                    new Gestionar().Leer("Empresa", "nombre"), JOptionPane.INFORMATION_MESSAGE);
            cargarDatos();
        }
    }

    private void abrirCategoria(Categoria c) {
        Frame f = JOptionPane.getFrameForComponent(this);
        frmNuevaCategoria dialog = new frmNuevaCategoria(f, true);
        dialog.setEditar(c != null);
        if (c != null) dialog.setCategoria(c);
        dialog.setVisible(true);
        dialog.dispose();
        cargarDatos();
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
        jPanel2 = new javax.swing.JPanel();
        btnNuevo = new javax.swing.JButton();
        btnEditar = new javax.swing.JButton();
        btnEliminar = new javax.swing.JButton();
        jScrollPane1 = new javax.swing.JScrollPane();
        jtInventario = new javax.swing.JTable();

        setClosable(true);
        setTitle("Ajuste de Categorias");

        jPanel2.setBackground(new java.awt.Color(153, 153, 153));

        btnNuevo.setFont(new java.awt.Font("Tahoma", 0, 12)); // NOI18N
        btnNuevo.setIcon(new javax.swing.ImageIcon(getClass().getResource("/Iconos/add32.png"))); // NOI18N
        btnNuevo.setText("Nuevo");
        btnNuevo.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnNuevoActionPerformed(evt);
            }
        });

        btnEditar.setFont(new java.awt.Font("Tahoma", 0, 12)); // NOI18N
        btnEditar.setIcon(new javax.swing.ImageIcon(getClass().getResource("/Iconos/edit32.png"))); // NOI18N
        btnEditar.setText("Editar");
        btnEditar.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnEditarActionPerformed(evt);
            }
        });

        btnEliminar.setFont(new java.awt.Font("Tahoma", 0, 12)); // NOI18N
        btnEliminar.setIcon(new javax.swing.ImageIcon(getClass().getResource("/Iconos/delete32.png"))); // NOI18N
        btnEliminar.setText("Borrar");
        btnEliminar.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnEliminarActionPerformed(evt);
            }
        });

        javax.swing.GroupLayout jPanel2Layout = new javax.swing.GroupLayout(jPanel2);
        jPanel2.setLayout(jPanel2Layout);
        jPanel2Layout.setHorizontalGroup(
            jPanel2Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel2Layout.createSequentialGroup()
                .addContainerGap(javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addComponent(btnNuevo)
                .addGap(50, 50, 50)
                .addComponent(btnEditar)
                .addGap(50, 50, 50)
                .addComponent(btnEliminar)
                .addContainerGap(javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
        );
        jPanel2Layout.setVerticalGroup(
            jPanel2Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel2Layout.createSequentialGroup()
                .addContainerGap()
                .addGroup(jPanel2Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(btnNuevo)
                    .addComponent(btnEditar)
                    .addComponent(btnEliminar))
                .addContainerGap(javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
        );

        jtInventario.setFont(new java.awt.Font("Trebuchet MS", 0, 14)); // NOI18N
        jtInventario.setModel(new javax.swing.table.DefaultTableModel(
            new Object [][] {
                {null, null, null}
            },
            new String [] {
                "Codigo", "Producto", "Categoria"
            }
        ));
        jtInventario.addKeyListener(new java.awt.event.KeyAdapter() {
            public void keyPressed(java.awt.event.KeyEvent evt) {
                jtInventarioKeyPressed(evt);
            }
        });
        jScrollPane1.setViewportView(jtInventario);

        javax.swing.GroupLayout jPanel1Layout = new javax.swing.GroupLayout(jPanel1);
        jPanel1.setLayout(jPanel1Layout);
        jPanel1Layout.setHorizontalGroup(
            jPanel1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addComponent(jPanel2, javax.swing.GroupLayout.Alignment.TRAILING, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
            .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, jPanel1Layout.createSequentialGroup()
                .addContainerGap()
                .addComponent(jScrollPane1, javax.swing.GroupLayout.DEFAULT_SIZE, 620, Short.MAX_VALUE)
                .addContainerGap())
        );
        jPanel1Layout.setVerticalGroup(
            jPanel1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel1Layout.createSequentialGroup()
                .addComponent(jPanel2, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)
                .addComponent(jScrollPane1, javax.swing.GroupLayout.DEFAULT_SIZE, 311, Short.MAX_VALUE)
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

    private void btnNuevoActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnNuevoActionPerformed
        abrirCategoria(null);
    }//GEN-LAST:event_btnNuevoActionPerformed

    private void btnEditarActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnEditarActionPerformed
        Categoria c = seleccionada();
        if (c != null) abrirCategoria(c);
    }//GEN-LAST:event_btnEditarActionPerformed

    private void btnEliminarActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnEliminarActionPerformed
        Categoria c = seleccionada();
        if (c == null) return;
        if (JOptionPane.showConfirmDialog(this, "¿Borrar la categoría " + c + "?",
                new Gestionar().Leer("Empresa", "nombre"), JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION
                && controlador.Eliminar(c)) {
            cargarDatos();
        }
    }//GEN-LAST:event_btnEliminarActionPerformed

    private void jtInventarioKeyPressed(java.awt.event.KeyEvent evt) {//GEN-FIRST:event_jtInventarioKeyPressed
        if (evt.getKeyCode() == java.awt.event.KeyEvent.VK_DELETE) btnEliminar.doClick();
    }//GEN-LAST:event_jtInventarioKeyPressed


    // Variables declaration - do not modify//GEN-BEGIN:variables
    private javax.swing.JButton btnEditar;
    private javax.swing.JButton btnEliminar;
    private javax.swing.JButton btnNuevo;
    private javax.swing.JPanel jPanel1;
    private javax.swing.JPanel jPanel2;
    private javax.swing.JScrollPane jScrollPane1;
    private javax.swing.JTable jtInventario;
    // End of variables declaration//GEN-END:variables
}
