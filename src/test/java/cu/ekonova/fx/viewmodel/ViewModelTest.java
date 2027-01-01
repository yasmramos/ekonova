package cu.ekonova.fx.viewmodel;

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

class ViewModelTest {

    private static final class Vista extends ViewModel {

        void ejecutarAccion(Runnable accion) {
            ejecutar(accion);
        }

        void publicarAviso(String texto) {
            avisar(texto);
        }

        Comando comandoPara(Runnable accion) {
            return comando(accion);
        }
    }

    @Test
    void publicaElAvisoDeLaAccion() {
        Vista vista = new Vista();
        vista.ejecutarAccion(() -> vista.publicarAviso("Guardado"));

        assertEquals("Guardado", vista.avisoProperty().get());
        assertNull(vista.errorProperty().get());
        assertFalse(vista.ocupadoProperty().get());
    }

    @Test
    void capturaLaExcepcionComoMensajeDeError() {
        Vista vista = new Vista();
        vista.ejecutarAccion(() -> {
            throw new IllegalStateException("Cuenta descuadrada");
        });

        assertEquals("Cuenta descuadrada", vista.errorProperty().get());
        assertFalse(vista.ocupadoProperty().get());
    }

    @Test
    void unComandoNoEjecutaSuAccionCuandoNoEsEjecutable() {
        Vista vista = new Vista();
        AtomicInteger ejecuciones = new AtomicInteger();
        Comando comando = vista.comandoPara(ejecuciones::incrementAndGet);

        comando.ejecutableProperty().set(false);
        comando.run();

        assertEquals(0, ejecuciones.get());
    }

    @Test
    void unComandoEjecutaSuAccionYActualizaElEstado() {
        Vista vista = new Vista();
        AtomicInteger ejecuciones = new AtomicInteger();
        Comando comando = vista.comandoPara(ejecuciones::incrementAndGet);

        comando.run();

        assertEquals(1, ejecuciones.get());
        assertFalse(comando.ejecutandoProperty().get());
    }
}
