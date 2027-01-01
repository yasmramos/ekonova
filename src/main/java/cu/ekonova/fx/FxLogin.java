package cu.ekonova.fx;

import cu.ekonova.fx.viewmodel.LoginViewModel;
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

    private final LoginViewModel viewModel;
    private final TextField usuario = new TextField();
    private final PasswordField clave = new PasswordField();
    private final Label error = new Label();

    public FxLogin(EkonovaFxApp app) {
        this.viewModel = new LoginViewModel(app.app(), app::entrar);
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
        usuario.setText(viewModel.usuarioProperty().get());
        clave.setText(viewModel.claveProperty().get());
        usuario.textProperty().bindBidirectional(viewModel.usuarioProperty());
        clave.textProperty().bindBidirectional(viewModel.claveProperty());
        error.getStyleClass().add("fx-error");
        error.setWrapText(true);
        error.textProperty().bind(viewModel.errorProperty());
        viewModel.errorProperty().addListener((o, a, b) -> {
            if (b != null) {
                viewModel.limpiarClave();
                clave.requestFocus();
            }
        });
        Button entrar = new Button("Entrar");
        entrar.getStyleClass().add("fx-btn");
        entrar.setMaxWidth(Double.MAX_VALUE);
        entrar.setDefaultButton(true);
        entrar.disableProperty().bind(viewModel.entrar().ejecutableProperty().not());
        entrar.setOnAction(e -> viewModel.entrar().run());
        clave.setOnAction(e -> viewModel.entrar().run());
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
}
