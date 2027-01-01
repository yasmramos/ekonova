package cu.ekonova.fx.viewmodel;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;

/**
 * Base de los ViewModel de la interfaz JavaFX. Concentra el estado de
 * presentacion (ocupado, avisos y errores) y ejecuta las acciones de los
 * comandos fuera de las vistas.
 */
public abstract class ViewModel {

    private final BooleanProperty ocupado = new SimpleBooleanProperty(false);
    private final StringProperty error = new SimpleStringProperty();
    private final StringProperty aviso = new SimpleStringProperty();

    protected final void ejecutar(Runnable accion) {
        if (ocupado.get()) {
            return;
        }
        ocupado.set(true);
        error.set(null);
        aviso.set(null);
        try {
            accion.run();
        } catch (Exception e) {
            error.set(mensaje(e));
        } finally {
            ocupado.set(false);
        }
    }

    protected final void avisar(String texto) {
        aviso.set(texto);
    }

    protected final void fallar(String texto) {
        error.set(texto);
    }

    protected final Comando comando(Runnable accion) {
        return new Comando(this, accion);
    }

    public final ReadOnlyBooleanProperty ocupadoProperty() {
        return ocupado;
    }

    public final ReadOnlyStringProperty errorProperty() {
        return error;
    }

    public final ReadOnlyStringProperty avisoProperty() {
        return aviso;
    }

    public final void limpiarMensajes() {
        error.set(null);
        aviso.set(null);
    }

    private static String mensaje(Throwable e) {
        return e.getMessage() == null || e.getMessage().isBlank() ? e.toString() : e.getMessage();
    }
}
