package cu.ekonova.fx;

import cu.ekonova.core.Usuario;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * Pantalla de acceso a Ekonova.
 */
public final class FxLogin extends StackPane {

    private final EkonovaFxApp app;
    private final TextField usuario = new TextField("admin");
    private final PasswordField clave = new PasswordField();
    private final Label error = new Label();

    public FxLogin(EkonovaFxApp app) {
        this.app = app;
        getStyleClass().add("fx-login");
        setPadding(new Insets(32));

        VBox marca = new VBox(14);
        marca.getStyleClass().add("fx-login-brand");
        marca.setPadding(new Insets(48));
        marca.setAlignment(Pos.CENTER_LEFT);
        Label logo = new Label("EKONOVA");
        logo.getStyleClass().add("fx-logo");
        Label subtitulo = new Label("Contabilidad cubana\nResolucion 340/2004");
        subtitulo.getStyleClass().add("fx-login-sub");
        Region aire = new Region();
        VBox.setVgrow(aire, Priority.ALWAYS);
        Label pie = new Label("Contabilidad  ·  Caja  ·  Inventario\nFacturacion  ·  Cobros  ·  Activos  ·  Nominas");
        pie.getStyleClass().add("fx-login-pie");
        marca.getChildren().addAll(logo, subtitulo, aire, pie);
        HBox.setHgrow(marca, Priority.ALWAYS);

        VBox formulario = new VBox(14);
        formulario.getStyleClass().add("fx-login-form");
        formulario.setPadding(new Insets(44));
        formulario.setMaxWidth(430);
        Label titulo = new Label("Iniciar sesion");
        titulo.getStyleClass().add("fx-h1");
        Label ayuda = new Label("Acceda con su usuario del sistema contable.");
        ayuda.getStyleClass().add("fx-muted");
        usuario.getStyleClass().add("fx-input");
        clave.getStyleClass().add("fx-input");
        usuario.setPromptText("Usuario");
        clave.setPromptText("Clave");
        error.getStyleClass().add("fx-error");
        error.setWrapText(true);
        Button entrar = new Button("Entrar");
        entrar.getStyleClass().add("fx-btn");
        entrar.setMaxWidth(Double.MAX_VALUE);
        entrar.setDefaultButton(true);
        entrar.setOnAction(e -> autenticar());
        clave.setOnAction(e -> autenticar());
        Label nota = new Label("Primer acceso: admin / admin123");
        nota.getStyleClass().add("fx-muted");
        nota.setStyle("-fx-font-size: 11px;");
        formulario.getChildren().addAll(titulo, ayuda, FxUtil.campo("Usuario", usuario),
                FxUtil.campo("Clave", clave), error, entrar, nota);

        HBox contenido = new HBox(marca, formulario);
        contenido.setAlignment(Pos.CENTER);
        contenido.setMaxWidth(1040);
        contenido.setMaxHeight(560);
        contenido.getStyleClass().add("fx-login-card");
        getChildren().add(contenido);
        Platform.runLater(clave::requestFocus);
    }

    private void autenticar() {
        error.setText("");
        try {
            Usuario u = app.app().autenticar(usuario.getText().trim(), clave.getText());
            app.entrar(u);
        } catch (Exception e) {
            error.setText(e.getMessage() == null ? "No se pudo iniciar sesion" : e.getMessage());
            clave.clear();
            clave.requestFocus();
        }
    }
}
