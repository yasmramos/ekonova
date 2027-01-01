package cu.ekonova.fx.viewmodel;

import cu.ekonova.Aplicacion;
import cu.ekonova.core.Usuario;

/** Estado y comandos de la ventana principal. */
public final class ShellViewModel extends ViewModel {

    private final Aplicacion app;
    private final Usuario usuario;

    public ShellViewModel(Aplicacion app, Usuario usuario) {
        this.app = app;
        this.usuario = usuario;
    }

    public void cambiarClave(String actual, String nueva, String repetir) {
        ejecutar(() -> {
            if (!nueva.equals(repetir)) {
                throw new IllegalArgumentException("Las claves nuevas no coinciden");
            }
            app.autenticar(usuario.login(), actual);
            app.usuarios.cambiarClave(usuario, usuario.login(), nueva);
            app.auditoria.registrar(usuario, "USUARIO.CLAVE", "usuario", usuario.login(),
                    "Cambio de clave desde la interfaz JavaFX");
            avisar("Clave actualizada correctamente.");
        });
    }
}
