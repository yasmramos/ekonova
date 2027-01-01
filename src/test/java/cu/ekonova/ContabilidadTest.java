package cu.ekonova;

import cu.ekonova.config.Config;
import cu.ekonova.contabilidad.Comprobante;
import cu.ekonova.contabilidad.Partida;
import cu.ekonova.contabilidad.Periodo;
import cu.ekonova.core.ReglaNegocioException;
import cu.ekonova.core.Usuario;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ContabilidadTest {

    @TempDir
    Path temp;

    private Aplicacion app;

    @BeforeEach
    void abrir() {
        app = new Aplicacion(new Config(temp, "Empresa de prueba", 0, false));
    }

    @AfterEach
    void cerrar() {
        app.close();
    }

    @Test
    void comprobanteCuadradoSePosteaYApareceEnElMayor() {
        Usuario usuario = app.sistema();
        Periodo periodo = app.periodos.vigente();
        Comprobante c = app.comprobantes.crear(usuario, LocalDate.now(), "OPERACION", "T-001",
                "Venta de prueba", "CUP", List.of(
                        Partida.de("101", "Caja", new BigDecimal("1000"), BigDecimal.ZERO),
                        Partida.de("401", "Venta", BigDecimal.ZERO, new BigDecimal("1000"))));
        assertEquals("CUADRADO", c.estado());

        Comprobante posteado = app.comprobantes.postear(usuario, c.id());
        assertEquals("POSTEADO", posteado.estado());
        assertEquals(1, posteado.numero());
        assertEquals(0, app.mayor.saldoCuenta("101", periodo.ejercicio(), periodo.mes())
                .compareTo(new BigDecimal("1000.00")));
        assertTrue(app.mayor.balanceComprobacion(periodo.ejercicio(), periodo.mes()).cuadrado());
        assertThrows(ReglaNegocioException.class, () -> app.comprobantes.eliminar(usuario, posteado.id()));
    }

    @Test
    void rechazaComprobanteDescuadradoYCuentaDeAgrupacion() {
        Usuario usuario = app.sistema();
        Comprobante descuadrado = app.comprobantes.crear(usuario, LocalDate.now(),
                "OPERACION", "T-002", "Descuadre", "CUP", List.of(
                        Partida.de("101", "Caja", new BigDecimal("1000"), BigDecimal.ZERO),
                        Partida.de("401", "Venta", BigDecimal.ZERO, new BigDecimal("900"))));
        assertEquals("DESCUADRADO", descuadrado.estado());
        assertThrows(ReglaNegocioException.class, () -> app.comprobantes.postear(usuario, descuadrado.id()));
        assertThrows(ReglaNegocioException.class, () -> app.comprobantes.crear(usuario, LocalDate.now(),
                "OPERACION", "T-003", "Cuenta de agrupacion", "CUP", List.of(
                        Partida.de("1", "Activo", new BigDecimal("10"), BigDecimal.ZERO),
                        Partida.de("401", "Venta", BigDecimal.ZERO, new BigDecimal("10")))));
        assertThrows(ReglaNegocioException.class, () -> app.comprobantes.crear(usuario, LocalDate.now(),
                "OPERACION", "", "Sin documento", "CUP", List.of(
                        Partida.de("101", "Caja", new BigDecimal("10"), BigDecimal.ZERO),
                        Partida.de("401", "Venta", BigDecimal.ZERO, new BigDecimal("10")))));
    }

    @Test
    void rechazaMovimientosEnPeriodoCerradoYMultimonedaConvierteACUP() {
        Usuario usuario = app.sistema();
        Periodo vigente = app.periodos.vigente();
        app.periodos.cerrar(vigente);
        try {
            assertThrows(ReglaNegocioException.class, () -> app.comprobantes.crear(usuario,
                    LocalDate.of(vigente.ejercicio(), vigente.mes(), 15), "OPERACION", "CERRADO",
                    "Periodo cerrado", "CUP", List.of(
                            Partida.de("101", "Caja", new BigDecimal("10"), BigDecimal.ZERO),
                            Partida.de("401", "Venta", BigDecimal.ZERO, new BigDecimal("10")))));
        } finally {
            app.periodos.abrir(vigente);
        }

        Comprobante usd = app.comprobantes.crear(usuario, LocalDate.now(), "OPERACION", "USD-1",
                "Venta en USD", "USD", List.of(
                        Partida.de("101", "Caja", new BigDecimal("10"), BigDecimal.ZERO),
                        Partida.de("401", "Venta", BigDecimal.ZERO, new BigDecimal("10"))));
        assertEquals(0, usd.partidas().get(0).debeCup().compareTo(new BigDecimal("240.00")));
    }
}
