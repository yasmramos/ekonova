package cu.ekonova.fx.viewmodel;

import cu.ekonova.Aplicacion;
import cu.ekonova.config.Config;
import cu.ekonova.contabilidad.Partida;
import cu.ekonova.contabilidad.Periodo;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ComprobantesViewModelTest {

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
    void creaYPosteaElComprobanteCapturadoPorLaVista() {
        Periodo periodo = app.periodos.vigente();
        CapturaComprobante captura = () -> Optional.of(new DatosComprobante(
                LocalDate.now(), "OPERACION", "T-100", "Venta de prueba", "CUP",
                List.of(Partida.de("101", "Caja", new BigDecimal("1000"), BigDecimal.ZERO),
                        Partida.de("401", "Venta", BigDecimal.ZERO, new BigDecimal("1000"))),
                true));
        ComprobantesViewModel viewModel = new ComprobantesViewModel(app, app.sistema(),
                periodo.ejercicio(), periodo.mes(), captura, mensaje -> true, new VisorNulo());

        viewModel.nuevo().run();

        assertEquals(1, viewModel.comprobantes().size());
        assertEquals("POSTEADO", viewModel.comprobantes().get(0).estado());
        assertTrue(viewModel.avisoProperty().get().contains("posteado"));
    }

    private static final class VisorNulo implements Visor {

        @Override
        public void texto(String titulo, String contenido) {
        }

        @Override
        public void reporte(String titulo, cu.ekonova.reportes.Reporte reporte) {
        }
    }
}
