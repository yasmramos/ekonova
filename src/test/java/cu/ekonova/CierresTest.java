package cu.ekonova;

import cu.ekonova.config.Config;
import cu.ekonova.contabilidad.Periodo;
import cu.ekonova.core.ConfirmacionRequeridaException;
import cu.ekonova.core.Usuario;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CierresTest {

    @TempDir
    Path temp;

    private Aplicacion app;

    @BeforeEach
    void abrir() {
        app = new Aplicacion(new Config(temp, "Empresa de prueba", 0, false));
        Demo.cargar(app);
    }

    @AfterEach
    void cerrar() {
        app.close();
    }

    @Test
    void cierreMensualExigeModulosYSalva() {
        Usuario usuario = app.sistema();
        Periodo periodo = app.periodos.vigente();
        for (String modulo : List.of("CAJA", "INVENTARIO", "COBROS", "FACTURACION", "ACTIVOS", "NOMINAS")) {
            app.periodos.cerrarModulo(usuario, modulo, periodo.ejercicio(), periodo.mes());
        }
        assertThrows(ConfirmacionRequeridaException.class,
                () -> app.cierres.cerrarMensual(usuario, false));
        app.cierres.cerrarMensual(usuario, true);
        if (periodo.mes() < 12) {
            Periodo siguiente = app.periodos.vigente();
            assertEquals(periodo.mes() + 1, siguiente.mes());
            assertEquals("ABIERTO", siguiente.estado());
        } else {
            assertEquals("CERRADO", app.periodos.obtener(periodo.ejercicio(), 12).estado());
        }
    }

    @Test
    void cierreAnualAbreEneroDelSiguienteEjercicio() {
        Periodo periodo = app.periodos.vigente();
        if (periodo.mes() != 12) {
            return;
        }
        Usuario usuario = app.sistema();
        for (String modulo : List.of("CAJA", "INVENTARIO", "COBROS", "FACTURACION", "ACTIVOS", "NOMINAS")) {
            app.periodos.cerrarModulo(usuario, modulo, periodo.ejercicio(), periodo.mes());
        }
        app.cierres.cerrarMensual(usuario, true);
        app.estados.emitir(usuario, periodo.ejercicio(), 12, "BALANCE GENERAL");
        app.estados.emitir(usuario, periodo.ejercicio(), 12, "ESTADO DE RESULTADOS");
        app.cierres.cerrarCuentasNominales(usuario, periodo.ejercicio());
        assertThrows(ConfirmacionRequeridaException.class,
                () -> app.cierres.cerrarAnual(usuario, periodo.ejercicio(), false));
        app.cierres.cerrarAnual(usuario, periodo.ejercicio(), true);
        Periodo enero = app.periodos.vigente();
        assertEquals(periodo.ejercicio() + 1, enero.ejercicio());
        assertEquals(1, enero.mes());
        assertEquals("ABIERTO", enero.estado());
    }
}
