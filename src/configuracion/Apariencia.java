package configuracion;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLaf;
import com.formdev.flatlaf.FlatLightLaf;
import java.util.HashMap;
import java.util.Map;
import javax.swing.UIManager;

/**
 * Apariencia moderna con FlatLaf: tema claro u oscuro, color de acento verde azulado (farmacia),
 * tamaño de texto y detalles comunes (esquinas, barras de desplazamiento, tablas).
 * La elección es de cada equipo (Inicio > Apariencia, guardada en Terminal.properties); la variable
 * FARMACIA_TEMA o apariencia.tema en sistfarmacia.properties siguen funcionando.
 * Si FlatLaf no pudiera cargarse, se usa la apariencia del sistema operativo.
 */
public final class Apariencia {

    private Apariencia() {
    }

    public static boolean esOscuro(String tema) {
        return "oscuro".equalsIgnoreCase(tema == null ? "" : tema.trim());
    }

    /** Aplica el tema y el tamaño de texto guardados para este equipo. */
    public static void aplicar() {
        aplicar(Terminal.getTema(), Terminal.getTamanoTexto());
    }

    /** Aplica un tema ("claro"/"oscuro") y tamaño de texto (por ciento). Las ventanas abiertas se actualizan aparte. */
    public static void aplicar(String tema, int textoPorciento) {
        try {
            boolean oscuro = esOscuro(tema);
            UIManager.put("Button.arc", 8);
            UIManager.put("Component.arc", 8);
            UIManager.put("TextComponent.arc", 6);
            UIManager.put("Table.showHorizontalLines", true);
            UIManager.put("Table.showVerticalLines", false);
            UIManager.put("Table.intercellSpacing", new java.awt.Dimension(0, 1));
            Map<String, String> extra = new HashMap<>();
            extra.put("@accentColor", oscuro ? "#14A394" : "#0F766E");
            if (textoPorciento != 100) {
                extra.put("defaultFont", textoPorciento + "%");
            }
            extra.put("Desktop.background", oscuro ? "#24272B" : "#E3E8EC");
            extra.put("Table.alternateRowColor", oscuro ? "#2F3236" : "#F6F8F9");
            extra.put("Table.selectionInactiveBackground", oscuro ? "#3A4A48" : "#DCEBE9");
            extra.put("Table.selectionInactiveForeground", oscuro ? "#E6E8EB" : "#1F2933");
            extra.put("TableHeader.height", "30");
            extra.put("TableHeader.separatorColor", oscuro ? "#4A4E53" : "#D5DADF");
            extra.put("TableHeader.bottomSeparatorColor", oscuro ? "#4A4E53" : "#C9CFD5");
            extra.put("ScrollBar.thumbArc", "999");
            extra.put("ScrollBar.thumbInsets", "2,2,2,2");
            extra.put("ScrollBar.width", "12");
            extra.put("ScrollBar.showButtons", "false");
            extra.put("TabbedPane.selectedBackground", oscuro ? "#45494D" : "#FFFFFF");
            extra.put("Component.focusWidth", "1");
            extra.put("MenuItem.selectionArc", "6");
            extra.put("Menu.selectionArc", "6");
            extra.put("MenuBar.itemMargins", "4,8,4,8");
            extra.put("PopupMenu.borderCornerRadius", "8");
            extra.put("InternalFrame.borderMargins", "1,1,1,1");
            FlatLaf.setGlobalExtraDefaults(extra);
            if (oscuro) {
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
