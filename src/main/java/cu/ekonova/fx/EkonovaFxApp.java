package cu.ekonova.fx;

import cu.ekonova.Aplicacion;
import cu.ekonova.Demo;
import cu.ekonova.config.Config;
import cu.ekonova.core.Usuario;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Rectangle2D;
import javafx.scene.Scene;
import javafx.stage.Screen;
import javafx.stage.Stage;

/**
 * Punto de entrada de la interfaz de escritorio JavaFX.
 */
public final class EkonovaFxApp extends Application {

    private static FxContext contexto;
    private Aplicacion app;
    private Stage stage;
    private boolean cerrada;

    public static void lanzar(String[] args) {
        Application.launch(EkonovaFxApp.class, args);
    }

    public static FxContext contexto() {
        return contexto;
    }

    @Override
    public void start(Stage stage) {
        this.stage = stage;
        Config config = Config.desde(getParameters().getRaw().toArray(String[]::new));
        app = new Aplicacion(config);
        if (config.demo()) {
            Demo.cargar(app);
        }
        stage.setTitle("Ekonova - Sistema contable cubano");
        stage.setMinWidth(1100);
        stage.setMinHeight(720);
        mostrarLogin();
        stage.show();
    }

    public void mostrarLogin() {
        contexto = null;
        Rectangle2D b = Screen.getPrimary().getVisualBounds();
        Scene scene = new Scene(new FxLogin(this), Math.min(1100, b.getWidth() - 60),
                Math.min(720, b.getHeight() - 60));
        FxUtil.css(scene);
        stage.setScene(scene);
        stage.setTitle("Ekonova - Acceso");
        stage.centerOnScreen();
    }

    public void entrar(Usuario usuario) {
        contexto = new FxContext(app, usuario, stage, this::mostrarLogin);
        Rectangle2D b = Screen.getPrimary().getVisualBounds();
        Scene scene = new Scene(new FxShell(contexto).raiz(), Math.min(1320, b.getWidth() - 40),
                Math.min(860, b.getHeight() - 50));
        FxUtil.css(scene);
        stage.setScene(scene);
        stage.setTitle("Ekonova - " + app.entidad());
        stage.centerOnScreen();
    }

    public Aplicacion app() {
        return app;
    }

    public Stage stage() {
        return stage;
    }

    @Override
    public void stop() {
        if (!cerrada && app != null) {
            cerrada = true;
            app.close();
        }
        Platform.exit();
    }
}
