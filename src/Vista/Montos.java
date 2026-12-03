package Vista;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/** Lectura y formato de montos en dólares ("$1,234.56"). */
public final class Montos {

    private static final DecimalFormat FORMATO = new DecimalFormat("$#,##0.00", DecimalFormatSymbols.getInstance(Locale.US));

    private Montos() {
    }

    /** Convierte el texto escrito por el usuario; null si no es un monto válido. Acepta "$" y separador de miles. */
    public static BigDecimal leer(String texto) {
        if (texto == null) {
            return null;
        }
        String limpio = texto.replace("$", "").replace(",", "").trim();
        if (limpio.isEmpty()) {
            return null;
        }
        try {
            BigDecimal v = new BigDecimal(limpio);
            return v.scale() > 2 ? null : v.setScale(2, RoundingMode.UNNECESSARY);
        } catch (NumberFormatException | ArithmeticException ex) {
            return null;
        }
    }

    public static String formato(BigDecimal valor) {
        synchronized (FORMATO) {
            return FORMATO.format(valor == null ? BigDecimal.ZERO : valor);
        }
    }
}
