package com.farmacia.pos.common;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Aritmética monetaria: siempre BigDecimal, redondeo HALF_UP a centavos. */
public final class Dinero {

    public static final BigDecimal CIEN = BigDecimal.valueOf(100);

    private Dinero() {
    }

    public static BigDecimal r2(BigDecimal v) {
        return v.setScale(2, RoundingMode.HALF_UP);
    }

    /** Porción de impuesto contenida en un monto que ya lo incluye. */
    public static BigDecimal impuestoIncluido(BigDecimal totalConImpuesto, BigDecimal pct) {
        if (pct.signum() == 0) {
            return BigDecimal.ZERO.setScale(2);
        }
        BigDecimal base = totalConImpuesto.divide(BigDecimal.ONE.add(pct.divide(CIEN)), 6, RoundingMode.HALF_UP);
        return r2(totalConImpuesto.subtract(base));
    }
}
