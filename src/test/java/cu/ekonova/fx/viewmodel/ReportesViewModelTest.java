package cu.ekonova.fx.viewmodel;

import cu.ekonova.Aplicacion;
import cu.ekonova.config.Config;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ReportesViewModelTest {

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
    void generaLaSolicitudDelTipoSeleccionado() {
        ReportesViewModel viewModel = new ReportesViewModel(app, solicitud -> "REPORTE " + solicitud);

        viewModel.generar().run();

        assertEquals("REPORTE balance", viewModel.salidaProperty().get());
    }

    @Test
    void generaLaSolicitudDelMayorConLaCuentaSeleccionada() {
        ReportesViewModel viewModel = new ReportesViewModel(app, solicitud -> "REPORTE " + solicitud);
        viewModel.tipoProperty().set("mayor");

        viewModel.generar().run();

        assertEquals("REPORTE mayor:101", viewModel.salidaProperty().get());
    }
}
