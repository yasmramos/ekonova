package cu.ekonova.fx;

import cu.ekonova.contabilidad.Periodo;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Ventana principal con navegacion lateral y barra de estado.
 */
public final class FxShell {

    private final FxContext ctx;
    private final BorderPane root = new BorderPane();
    private final StackPane contenido = new StackPane();
    private final Label titulo = new Label();
    private final Label empresa = new Label();
    private final Label periodo = new Label();
    private final Label usuario = new Label();
    private final Map<String, Button> botones = new LinkedHashMap<>();
    private String actual = "inicio";

    public FxShell(FxContext ctx) {
        this.ctx = ctx;
        root.getStyleClass().add("fx-root");
        root.setLeft(sidebar());
        root.setTop(topbar());
        root.setCenter(contenido);
        contenido.setPadding(new Insets(22));
        navegar("inicio");
    }

    public Parent raiz() {
        return root;
    }

    public FxContext contexto() {
        return ctx;
    }

    public void navegar(String clave) {
        actual = clave;
        botones.forEach((k, b) -> b.getStyleClass().remove("fx-nav-active"));
        Button b = botones.get(clave);
        if (b != null) {
            b.getStyleClass().add("fx-nav-active");
        }
        Parent vista = switch (clave) {
            case "comprobantes" ->
                FxContabilidad.comprobantes(ctx, this);
            case "mayor" ->
                FxContabilidad.mayor(ctx, this);
            case "balance" ->
                FxContabilidad.balance(ctx, this);
            case "apertura" ->
                FxContabilidad.apertura(ctx, this);
            case "cierres" ->
                FxContabilidad.cierres(ctx, this);
            case "caja" ->
                FxModulos.caja(ctx, this);
            case "inventario" ->
                FxModulos.inventario(ctx, this);
            case "facturacion" ->
                FxModulos.facturacion(ctx, this);
            case "cobros" ->
                FxModulos.cobros(ctx, this);
            case "activos" ->
                FxModulos.activos(ctx, this);
            case "nominas" ->
                FxModulos.nominas(ctx, this);
            case "reportes" ->
                FxReportes.reportes(ctx, this);
            case "auditoria" ->
                FxReportes.auditoria(ctx, this);
            case "ayuda" ->
                FxReportes.ayuda(ctx, this);
            default ->
                FxDashboard.crear(ctx, this);
        };
        titulo.setText(switch (clave) {
            case "inicio" ->
                "Inicio";
            case "comprobantes" ->
                "Comprobantes";
            case "mayor" ->
                "Mayor";
            case "balance" ->
                "Balance de comprobacion";
            case "apertura" ->
                "Apertura de saldos";
            case "cierres" ->
                "Cierres y estados financieros";
            case "caja" ->
                "Efectivo, caja y banco";
            case "inventario" ->
                "Inventarios";
            case "facturacion" ->
                "Facturacion";
            case "cobros" ->
                "Cobros y pagos";
            case "activos" ->
                "Activos fijos";
            case "nominas" ->
                "Nominas";
            case "reportes" ->
                "Reportes";
            case "auditoria" ->
                "Auditoria y salvas";
            case "ayuda" ->
                "Ayuda";
            default ->
                "Inicio";
        });
        contenido.getChildren().setAll(vista);
        actualizarBarra();
    }

    private void actualizarBarra() {
        empresa.setText(ctx.entidad());
        Periodo p = ctx.periodo();
        periodo.setText("Periodo: " + p.descripcion() + "  ·  " + p.estado());
        usuario.setText("Usuario: " + ctx.usuario().nombre() + " (" + ctx.usuario().rol() + ")");
    }

    public void recargar() {
        navegar(actual);
    }

    private VBox sidebar() {
        VBox lado = new VBox(6);
        lado.getStyleClass().add("fx-sidebar");
        lado.setPrefWidth(248);
        lado.setPadding(new Insets(22, 14, 18, 14));

        Label marca = new Label("EKONOVA");
        marca.getStyleClass().add("fx-sidebar-brand");
        Label sub = new Label("CONTABILIDAD CUBA");
        sub.getStyleClass().add("fx-sidebar-sub");
        lado.getChildren().addAll(marca, sub, new Region() {
            {
                setMinHeight(16);
            }
        });

        lado.getChildren().add(seccion("OPERACION"));
        lado.getChildren().add(nav("inicio", "  Inicio"));
        lado.getChildren().add(nav("comprobantes", "  Comprobantes"));
        lado.getChildren().add(nav("mayor", "  Mayor"));
        lado.getChildren().add(nav("balance", "  Balance"));
        lado.getChildren().add(nav("apertura", "  Apertura de saldos"));
        lado.getChildren().add(nav("cierres", "  Cierres"));

        lado.getChildren().add(seccion("MODULOS"));
        lado.getChildren().add(nav("caja", "  Caja y banco"));
        lado.getChildren().add(nav("inventario", "  Inventarios"));
        lado.getChildren().add(nav("facturacion", "  Facturacion"));
        lado.getChildren().add(nav("cobros", "  Cobros y pagos"));
        lado.getChildren().add(nav("activos", "  Activos fijos"));
        lado.getChildren().add(nav("nominas", "  Nominas"));

        lado.getChildren().add(seccion("CONTROL"));
        lado.getChildren().add(nav("reportes", "  Reportes"));
        lado.getChildren().add(nav("auditoria", "  Auditoria y salvas"));
        lado.getChildren().add(nav("ayuda", "  Ayuda"));

        Region aire = new Region();
        VBox.setVgrow(aire, Priority.ALWAYS);
        Label pie = new Label("Ekonova 1.0\nResolucion 340/2004\nMFP - Cuba");
        pie.getStyleClass().add("fx-sidebar-pie");
        lado.getChildren().addAll(aire, pie);
        return lado;
    }

    private Label seccion(String texto) {
        Label l = new Label(texto);
        l.getStyleClass().add("fx-nav-section");
        VBox.setMargin(l, new Insets(14, 0, 2, 12));
        return l;
    }

    private Button nav(String clave, String texto) {
        Button b = new Button(texto);
        b.getStyleClass().add("fx-nav-button");
        b.setMaxWidth(Double.MAX_VALUE);
        b.setOnAction(e -> navegar(clave));
        botones.put(clave, b);
        return b;
    }

    private HBox topbar() {
        HBox barra = new HBox(14);
        barra.getStyleClass().add("fx-topbar");
        barra.setAlignment(Pos.CENTER_LEFT);
        barra.setPadding(new Insets(14, 22, 14, 22));
        titulo.getStyleClass().add("fx-topbar-title");

        empresa.setText(ctx.entidad());
        empresa.getStyleClass().add("fx-topbar-info");
        Periodo p = ctx.periodo();
        periodo.setText("Periodo: " + p.descripcion() + "  ·  " + p.estado());
        periodo.getStyleClass().add("fx-topbar-info");
        usuario.setText("Usuario: " + ctx.usuario().nombre() + " (" + ctx.usuario().rol() + ")");
        usuario.getStyleClass().add("fx-topbar-info");

        Button clave = new Button("Clave");
        clave.getStyleClass().add("fx-topbar-button");
        clave.setOnAction(e -> cambiarClave());
        Button salir = new Button("Salir");
        salir.getStyleClass().add("fx-topbar-button");
        salir.setOnAction(e -> {
            if (FxUtil.confirmar("Cerrar la sesion actual?")) {
                ctx.cerrarSesion().run();
            }
        });
        barra.getChildren().addAll(titulo, FxUtil.espacio(), empresa, periodo, usuario, clave, salir);
        return barra;
    }

    private void cambiarClave() {
        PasswordField actual = new PasswordField();
        PasswordField nueva = new PasswordField();
        PasswordField repetir = new PasswordField();
        VBox caja = new VBox(10,
                FxUtil.campo("Clave actual", actual),
                FxUtil.campo("Clave nueva", nueva),
                FxUtil.campo("Repetir clave nueva", repetir));
        caja.setPrefWidth(380);
        if (!FxUtil.dialogo("Cambiar clave", caja, "Actualizar clave")) {
            return;
        }
        try {
            if (!nueva.getText().equals(repetir.getText())) {
                throw new IllegalArgumentException("Las claves nuevas no coinciden");
            }
            ctx.app().autenticar(ctx.usuario().login(), actual.getText());
            ctx.app().usuarios.cambiarClave(ctx.usuario(), ctx.usuario().login(), nueva.getText());
            ctx.app().auditoria.registrar(ctx.usuario(), "USUARIO.CLAVE", "usuario", ctx.usuario().login(),
                    "Cambio de clave desde la interfaz JavaFX");
            FxUtil.info("Clave actualizada correctamente.");
        } catch (Exception e) {
            FxUtil.error(e);
        }
    }
}
