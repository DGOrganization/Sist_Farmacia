package configuracion;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLightLaf;
import javax.swing.UIManager;

/**
 * Apariencia moderna con FlatLaf (reemplaza Nimbus de 2017): tipografía y controles actuales,
 * escalado correcto en pantallas de alta densidad y tema claro u oscuro configurable
 * (apariencia.tema en sistfarmacia.properties o variable FARMACIA_TEMA).
 * Si FlatLaf no pudiera cargarse, se usa la apariencia del sistema operativo.
 */
public final class Apariencia {

    private Apariencia() {
    }

    public static void aplicar() {
        try {
            UIManager.put("Button.arc", 8);
            UIManager.put("Component.arc", 8);
            UIManager.put("TextComponent.arc", 6);
            UIManager.put("Table.showHorizontalLines", true);
            UIManager.put("Table.intercellSpacing", new java.awt.Dimension(0, 1));
            if ("oscuro".equalsIgnoreCase(ConfigConexion.tema())) {
                FlatDarkLaf.setup();
            } else {
                FlatLightLaf.setup();
            }
        } catch (RuntimeException | LinkageError ex) {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignorada) {
                // Se conserva la apariencia por defecto de Swing.
            }
        }
    }
}
