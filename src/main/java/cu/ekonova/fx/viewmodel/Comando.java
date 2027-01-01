package cu.ekonova.fx.viewmodel;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;

/** Accion observable que una vista puede enlazar a un boton o menu. */
public final class Comando implements Runnable {

    private final ViewModel viewModel;
    private final Runnable accion;
    private final BooleanProperty ejecutable = new SimpleBooleanProperty(true);
    private final BooleanProperty ejecutando = new SimpleBooleanProperty(false);

    Comando(ViewModel viewModel, Runnable accion) {
        this.viewModel = viewModel;
        this.accion = accion;
    }

    @Override
    public void run() {
        if (!ejecutable.get()) {
            return;
        }
        ejecutando.set(true);
        try {
            viewModel.ejecutar(accion);
        } finally {
            ejecutando.set(false);
        }
    }

    public BooleanProperty ejecutableProperty() {
        return ejecutable;
    }

    public ReadOnlyBooleanProperty ejecutandoProperty() {
        return ejecutando;
    }
}
