package cu.ekonova.core;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Operaciones monetarias con redondeo contable a dos decimales.
 */
public final class Dinero {

    public static final int ESCALA = 2;
    public static final RoundingMode REDONDEO = RoundingMode.HALF_UP;

    private Dinero() {
    }

    public static BigDecimal cero() {
        return BigDecimal.ZERO.setScale(ESCALA, REDONDEO);
    }

    public static BigDecimal de(BigDecimal valor) {
        return (valor == null ? BigDecimal.ZERO : valor).setScale(ESCALA, REDONDEO);
    }

    public static BigDecimal de(double valor) {
        return BigDecimal.valueOf(valor).setScale(ESCALA, REDONDEO);
    }

    public static BigDecimal multiplicar(BigDecimal a, BigDecimal b) {
        return de(a.multiply(b));
    }

    public static BigDecimal porcentaje(BigDecimal base, BigDecimal pct) {
        return de(base.multiply(pct).divide(BigDecimal.valueOf(100), 10, REDONDEO));
    }

    public static boolean iguales(BigDecimal a, BigDecimal b) {
        return de(a).compareTo(de(b)) == 0;
    }

    public static String formato(BigDecimal valor) {
        return String.format("%,.2f", de(valor));
    }
}
