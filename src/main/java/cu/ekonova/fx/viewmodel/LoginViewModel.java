package cu.ekonova.fx.viewmodel;

import cu.ekonova.Aplicacion;
import cu.ekonova.core.Usuario;
import javafx.beans.binding.Bindings;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;

import java.util.function.Consumer;

/** Estado y comandos de la pantalla de acceso. */
public final class LoginViewModel extends ViewModel {

    private final Aplicacion app;
    private final Consumer<Usuario> alEntrar;
    private final StringProperty usuario = new SimpleStringProperty("admin");
    private final StringProperty clave = new SimpleStringProperty("");
    private final Comando entrar;

    public LoginViewModel(Aplicacion app, Consumer<Usuario> alEntrar) {
        this.app = app;
        this.alEntrar = alEntrar;
        this.entrar = comando(() -> alEntrar.accept(app.autenticar(usuario.get().trim(), clave.get())));
        entrar.ejecutableProperty().bind(Bindings.createBooleanBinding(
                () -> !usuario.get().isBlank() && !clave.get().isBlank(), usuario, clave));
    }

    public StringProperty usuarioProperty() {
        return usuario;
    }

    public StringProperty claveProperty() {
        return clave;
    }

    public Comando entrar() {
        return entrar;
    }

    public void limpiarClave() {
        clave.set("");
    }
}
