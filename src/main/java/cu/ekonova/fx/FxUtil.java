package cu.ekonova.fx;

import cu.ekonova.contabilidad.Cuenta;
import cu.ekonova.core.Dinero;
import cu.ekonova.fx.viewmodel.ViewModel;
import cu.ekonova.fx.viewmodel.Visor;
import cu.ekonova.reportes.Reporte;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputControl;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import javafx.util.StringConverter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/**
 * Utilidades compartidas por las pantallas JavaFX.
 */
public final class FxUtil {

    private FxUtil() {
    }

    public static void css(Scene scene) {
        var url = FxUtil.class.getResource("/fx.css");
        if (url != null) {
            scene.getStylesheets().add(url.toExternalForm());
        }
    }

    /** Presenta los avisos y errores publicados por un ViewModel. */
    public static void mensajes(ViewModel viewModel) {
        viewModel.errorProperty().addListener((o, a, b) -> {
            if (b != null && !b.isBlank()) {
                error(new IllegalStateException(b));
            }
        });
        viewModel.avisoProperty().addListener((o, a, b) -> {
            if (b != null && !b.isBlank()) {
                info(b);
            }
        });
    }

    /** Adaptador de la capa de vista para que los ViewModel muestren reportes. */
    public static Visor visor() {
        return new Visor() {
            @Override
            public void texto(String titulo, String contenido) {
                FxUtil.texto(titulo, contenido);
            }

            @Override
            public void reporte(String titulo, Reporte reporte) {
                FxUtil.reporte(titulo, reporte);
            }
        };
    }

    public static Label h1(String texto) {
        Label l = new Label(texto);
        l.getStyleClass().add("fx-h1");
        return l;
    }

    public static Label h2(String texto) {
        Label l = new Label(texto);
        l.getStyleClass().add("fx-h2");
        return l;
    }

    public static Label muted(String texto) {
        Label l = new Label(texto);
        l.getStyleClass().add("fx-muted");
        return l;
    }

    public static Label badge(String texto, String clase) {
        Label l = new Label(texto);
        l.getStyleClass().addAll("fx-badge", clase);
        return l;
    }

    public static Region espacio() {
        Region r = new Region();
        HBox.setHgrow(r, Priority.ALWAYS);
        return r;
    }

    public static Button boton(String texto, Runnable accion) {
        Button b = new Button(texto);
        b.getStyleClass().add("fx-btn");
        b.setOnAction(e -> accion.run());
        return b;
    }

    public static Button botonSec(String texto, Runnable accion) {
        Button b = new Button(texto);
        b.getStyleClass().add("fx-btn-sec");
        b.setOnAction(e -> accion.run());
        return b;
    }

    public static Button botonPeligro(String texto, Runnable accion) {
        Button b = new Button(texto);
        b.getStyleClass().add("fx-btn-danger");
        b.setOnAction(e -> accion.run());
        return b;
    }

    public static HBox barra(Node... nodos) {
        HBox h = new HBox(8, nodos);
        h.setAlignment(Pos.CENTER_LEFT);
        h.getStyleClass().add("fx-toolbar");
        return h;
    }

    public static FlowPane acciones(Node... nodos) {
        FlowPane p = new FlowPane(8, 8, nodos);
        p.setAlignment(Pos.CENTER_LEFT);
        p.getStyleClass().add("fx-toolbar");
        return p;
    }

    public static VBox tarjeta(String titulo, Node... contenido) {
        VBox caja = new VBox(10);
        caja.getStyleClass().add("fx-card");
        if (titulo != null && !titulo.isBlank()) {
            caja.getChildren().add(h2(titulo));
        }
        caja.getChildren().addAll(contenido);
        return caja;
    }

    public static VBox campo(String etiqueta, Node control) {
        VBox v = new VBox(4, new Label(etiqueta), control);
        v.getStyleClass().add("fx-field");
        return v;
    }

    public static TextField texto(String prompt) {
        TextField t = new TextField();
        t.setPromptText(prompt);
        return t;
    }

    public static TextArea areaTexto(String prompt) {
        TextArea t = new TextArea();
        t.setPromptText(prompt);
        t.setWrapText(false);
        t.getStyleClass().add("fx-code");
        return t;
    }

    public static <T> ComboBox<T> combo(List<T> valores) {
        ComboBox<T> c = new ComboBox<>(FXCollections.observableArrayList(valores));
        c.setMaxWidth(Double.MAX_VALUE);
        return c;
    }

    public static DatePicker fecha(LocalDate valor) {
        DatePicker p = new DatePicker(valor == null ? LocalDate.now() : valor);
        p.setMaxWidth(Double.MAX_VALUE);
        return p;
    }

    public static <T> TableColumn<T, String> col(String titulo, Function<T, String> valor, double ancho) {
        TableColumn<T, String> c = new TableColumn<>(titulo);
        c.setCellValueFactory(d -> new ReadOnlyStringWrapper(valor.apply(d.getValue())));
        c.setPrefWidth(ancho);
        return c;
    }

    public static <T> TableColumn<T, String> colNum(String titulo, Function<T, String> valor, double ancho) {
        TableColumn<T, String> c = col(titulo, valor, ancho);
        c.setStyle("-fx-alignment: CENTER-RIGHT;");
        return c;
    }

    @SafeVarargs
    public static <T> TableView<T> tabla(TableColumn<T, ?>... columnas) {
        TableView<T> t = new TableView<>();
        t.getColumns().addAll(columnas);
        t.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        t.setPlaceholder(new Label("Sin registros"));
        t.getStyleClass().add("fx-table");
        VBox.setVgrow(t, Priority.ALWAYS);
        return t;
    }

    public static ComboBox<Cuenta> cuentaCombo(List<Cuenta> cuentas) {
        ComboBox<Cuenta> c = new ComboBox<>(FXCollections.observableArrayList(cuentas));
        c.setEditable(true);
        c.setVisibleRowCount(15);
        c.setMaxWidth(Double.MAX_VALUE);
        c.setConverter(new StringConverter<>() {
            @Override
            public String toString(Cuenta c) {
                return c == null ? "" : c.descripcionCompleta();
            }

            @Override
            public Cuenta fromString(String s) {
                if (s == null || s.isBlank()) {
                    return null;
                }
                String code = s.split(" - ")[0].trim();
                return cuentas.stream().filter(c -> c.codigo().equals(code)).findFirst()
                        .or(() -> cuentas.stream().filter(c -> c.descripcionCompleta()
                                .equalsIgnoreCase(s.trim())).findFirst()).orElse(null);
            }
        });
        return c;
    }

    public static StringConverter<Cuenta> cuentaConverter() {
        return new StringConverter<>() {
            @Override
            public String toString(Cuenta c) {
                return c == null ? "" : c.codigo() + " - " + c.nombre();
            }

            @Override
            public Cuenta fromString(String s) {
                return null;
            }
        };
    }

    public static String money(BigDecimal valor) {
        return valor == null ? "" : Dinero.formato(valor);
    }

    public static String fechaTexto(LocalDate valor) {
        return valor == null ? "" : valor.format(DateTimeFormatter.ofPattern("dd/MM/yy"));
    }

    public static BigDecimal decimal(String texto) {
        if (texto == null || texto.isBlank()) {
            return BigDecimal.ZERO;
        }
        String limpio = texto.trim().replace(" ", "");
        if (limpio.contains(",") && limpio.contains(".")) {
            limpio = limpio.replace(",", "");
        } else if (limpio.contains(",")) {
            limpio = limpio.replace(",", ".");
        }
        return new BigDecimal(limpio);
    }

    public static Optional<Window> ventana() {
        return Window.getWindows().stream().filter(Window::isShowing).findFirst();
    }

    private static ButtonType aceptar() {
        return new ButtonType("Aceptar", ButtonBar.ButtonData.OK_DONE);
    }

    private static ButtonType cancelar() {
        return new ButtonType("Cancelar", ButtonBar.ButtonData.CANCEL_CLOSE);
    }

    private static ButtonType cerrar() {
        return new ButtonType("Cerrar", ButtonBar.ButtonData.CANCEL_CLOSE);
    }

    public static void info(String mensaje) {
        Alert a = new Alert(Alert.AlertType.INFORMATION);
        a.setTitle("Ekonova");
        a.setHeaderText(null);
        a.setContentText(mensaje);
        a.getButtonTypes().setAll(aceptar());
        ventana().ifPresent(a::initOwner);
        a.showAndWait();
    }

    public static void error(Throwable e) {
        Alert a = new Alert(Alert.AlertType.ERROR);
        a.setTitle("Ekonova");
        a.setHeaderText("No se pudo completar la operacion");
        a.setContentText(e.getMessage() == null ? e.toString() : e.getMessage());
        a.getButtonTypes().setAll(aceptar());
        ventana().ifPresent(a::initOwner);
        a.showAndWait();
    }

    public static boolean confirmar(String mensaje) {
        Alert a = new Alert(Alert.AlertType.CONFIRMATION);
        a.setTitle("Confirmar");
        a.setHeaderText(null);
        a.setContentText(mensaje);
        ButtonType si = aceptar();
        a.getButtonTypes().setAll(cancelar(), si);
        ventana().ifPresent(a::initOwner);
        return a.showAndWait().filter(b -> b == si).isPresent();
    }

    public static boolean dialogo(String titulo, Node contenido, String textoOk) {
        Dialog<ButtonType> d = new Dialog<>();
        d.setTitle(titulo);
        d.setHeaderText(null);
        d.getDialogPane().setContent(contenido);
        ButtonType ok = new ButtonType(textoOk, ButtonBar.ButtonData.OK_DONE);
        d.getDialogPane().getButtonTypes().addAll(cancelar(), ok);
        var css = FxUtil.class.getResource("/fx.css");
        if (css != null) {
            d.getDialogPane().getStylesheets().add(css.toExternalForm());
        }
        ventana().ifPresent(d::initOwner);
        return d.showAndWait().filter(b -> b == ok).isPresent();
    }

    public static Optional<String> pedirTexto(String titulo, String etiqueta, String valorInicial) {
        TextInputControl control = new TextField(valorInicial == null ? "" : valorInicial);
        VBox caja = new VBox(6, new Label(etiqueta), control);
        caja.setPadding(new Insets(4));
        if (dialogo(titulo, caja, "Aceptar")) {
            return Optional.of(control.getText());
        }
        return Optional.empty();
    }

    public static void texto(String titulo, String contenido) {
        TextArea area = areaTexto("");
        area.setText(contenido == null ? "" : contenido);
        area.setEditable(false);
        VBox caja = new VBox(8, area);
        VBox.setVgrow(area, Priority.ALWAYS);
        caja.setPrefSize(980, 640);
        Dialog<ButtonType> d = new Dialog<>();
        d.setTitle(titulo);
        d.setHeaderText(null);
        d.getDialogPane().setContent(caja);
        d.getDialogPane().getButtonTypes().add(cerrar());
        var css = FxUtil.class.getResource("/fx.css");
        if (css != null) {
            d.getDialogPane().getStylesheets().add(css.toExternalForm());
        }
        ventana().ifPresent(d::initOwner);
        d.showAndWait();
    }

    public static void reporte(String titulo, Reporte r) {
        TextArea area = areaTexto("");
        area.setText(r.texto());
        area.setEditable(false);
        VBox caja = new VBox(8, area);
        VBox.setVgrow(area, Priority.ALWAYS);
        caja.setPrefSize(980, 640);
        Dialog<ButtonType> d = new Dialog<>();
        d.setTitle(titulo);
        d.setHeaderText(null);
        d.getDialogPane().setContent(caja);
        ButtonType guardar = new ButtonType("Guardar", ButtonBar.ButtonData.LEFT);
        d.getDialogPane().getButtonTypes().addAll(guardar, cerrar());
        var css = FxUtil.class.getResource("/fx.css");
        if (css != null) {
            d.getDialogPane().getStylesheets().add(css.toExternalForm());
        }
        ventana().ifPresent(d::initOwner);
        d.showAndWait().ifPresent(b -> {
            if (b == guardar) {
                try {
                    var ruta = r.guardar(EkonovaFxApp.contexto().app().config.rutaReportes());
                    info("Reporte guardado en:\n" + ruta);
                } catch (Exception e) {
                    error(e);
                }
            }
        });
    }

    public static void ejecutar(Runnable accion) {
        try {
            accion.run();
        } catch (Exception e) {
            error(e);
        }
    }
}
