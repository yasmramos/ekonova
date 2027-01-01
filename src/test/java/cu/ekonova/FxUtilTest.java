package cu.ekonova;

import cu.ekonova.fx.FxUtil;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FxUtilTest {

    @Test
    void formateaFechasCortasParaLasTablas() {
        assertEquals("05/03/26", FxUtil.fechaTexto(LocalDate.of(2026, 3, 5)));
        assertEquals("", FxUtil.fechaTexto(null));
    }

    @Test
    void aceptaImportesConComaOPuntoDecimal() {
        assertEquals(new BigDecimal("1234.56"), FxUtil.decimal("1,234.56"));
        assertEquals(new BigDecimal("1234.56"), FxUtil.decimal("1234,56"));
        assertEquals(BigDecimal.ZERO, FxUtil.decimal(" "));
    }
}
