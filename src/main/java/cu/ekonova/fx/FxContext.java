package cu.ekonova.fx;

import cu.ekonova.Aplicacion;
import cu.ekonova.contabilidad.Periodo;
import cu.ekonova.core.Usuario;
import javafx.stage.Stage;

/**
 * Contexto de la sesion JavaFX: aplicacion, usuario y ventana principal.
 */
public record FxContext(Aplicacion app, Usuario usuario, Stage stage, Runnable cerrarSesion) {

    public Periodo periodo() {
        return app.periodos.vigente();
    }

    public int ejercicio() {
        return periodo().ejercicio();
    }

    public int mes() {
        return periodo().mes();
    }

    public String entidad() {
        return app.entidad();
    }
}
