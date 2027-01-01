package cu.ekonova.fx;

import cu.ekonova.Main;
import cu.ekonova.auditoria.Auditoria;
import cu.ekonova.auditoria.RespaldoService;
import cu.ekonova.contabilidad.Cuenta;
import cu.ekonova.fx.viewmodel.AuditoriaViewModel;
import cu.ekonova.fx.viewmodel.ReportesViewModel;
import javafx.geometry.Insets;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/** Reportes, auditoria, salvas y ayuda. */
public final class FxReportes {

    private FxReportes() {
    }

    public static Parent reportes(FxContext ctx, FxShell shell) {
        BorderPane raiz = new BorderPane();
        raiz.setPadding(new Insets(2));
        ReportesViewModel viewModel = new ReportesViewModel(ctx.app(),
                solicitud -> Main.imprimirReporte(ctx.app(), solicitud));
        FxUtil.mensajes(viewModel);

        ComboBox<String> tipo = FxUtil.combo(viewModel.tipos());
        tipo.setConverter(new javafx.util.StringConverter<>() {
            @Override
            public String toString(String s) {
                return s == null ? "" : viewModel.nombres().getOrDefault(s, s);
            }

            @Override
            public String fromString(String s) {
                return null;
            }
        });
        tipo.setValue(viewModel.tipoProperty().get());
        tipo.valueProperty().bindBidirectional(viewModel.tipoProperty());
        ComboBox<Cuenta> cuenta = FxUtil.cuentaCombo(viewModel.cuentas());
        cuenta.setValue(viewModel.cuentaProperty().get());
        cuenta.valueProperty().bindBidirectional(viewModel.cuentaProperty());
        DatePicker corte = FxUtil.fecha(viewModel.corteProperty().get());
        corte.setValue(viewModel.corteProperty().get());
        corte.valueProperty().bindBidirectional(viewModel.corteProperty());
        TextArea salida = FxUtil.areaTexto("El reporte aparecera aqui.");
        salida.setEditable(false);
        salida.textProperty().bind(viewModel.salidaProperty());
        VBox.setVgrow(salida, Priority.ALWAYS);

        Button ver = FxUtil.boton("Generar reporte", viewModel.generar());
        Button guardar = FxUtil.botonSec("Guardar en archivo", viewModel.guardar());
        Button imprimir = FxUtil.botonSec("Imprimir", viewModel.imprimir());

        HBox parametros = FxUtil.barra(new Label("Reporte"), tipo,
                new Label("Cuenta (mayor)"), cuenta, new Label("Corte"), corte, FxUtil.espacio());
        var acciones = FxUtil.acciones(ver, guardar, imprimir);
        VBox centro = FxUtil.tarjeta(null, salida);
        VBox.setVgrow(centro, Priority.ALWAYS);
        raiz.setTop(new VBox(10, FxUtil.h1("Reportes"),
                FxUtil.muted("Estados financieros y listados reglamentarios en formato tabular."), parametros,
                acciones));
        raiz.setCenter(centro);
        viewModel.generar().run();
        return raiz;
    }

    public static Parent auditoria(FxContext ctx, FxShell shell) {
        BorderPane raiz = new BorderPane();
        raiz.setPadding(new Insets(2));
        AuditoriaViewModel viewModel = new AuditoriaViewModel(ctx.app(), ctx.usuario(),
                FxUtil::confirmar, FxUtil.visor(), shell);
        FxUtil.mensajes(viewModel);
        TableView<Auditoria.Registro> trazas = FxUtil.tabla(
                FxUtil.col("Fecha", r -> r.fecha().toString().replace('T', ' '), 165),
                FxUtil.col("Usuario", Auditoria.Registro::usuario, 100),
                FxUtil.col("Proceso", Auditoria.Registro::proceso, 180),
                FxUtil.col("Entidad", Auditoria.Registro::entidad, 120),
                FxUtil.col("Detalle", Auditoria.Registro::detalle, 600));
        TableView<RespaldoService.RegistroSalva> salvas = FxUtil.tabla(
                FxUtil.col("Fecha", s -> s.fecha().toString().replace('T', ' '), 165),
                FxUtil.col("Usuario", RespaldoService.RegistroSalva::usuario, 100),
                FxUtil.col("Tipo", RespaldoService.RegistroSalva::tipo, 120),
                FxUtil.col("Ruta", RespaldoService.RegistroSalva::ruta, 500));
        trazas.setItems(viewModel.trazas());
        salvas.setItems(viewModel.salvas());
        viewModel.salvaSeleccionadaProperty().bind(salvas.getSelectionModel().selectedItemProperty());
        Button crear = FxUtil.boton("Crear salva", viewModel.crear());
        Button restaurar = FxUtil.botonPeligro("Restaurar", viewModel.restaurar());
        Button exportar = FxUtil.botonSec("Exportar CSV", viewModel.exportar());
        Button traza = FxUtil.botonSec("Reporte de trazas", viewModel.reporteTrazas());

        VBox top = new VBox(10, FxUtil.h1("Auditoria y salvas"),
                FxUtil.muted("Traza de procesos y respaldo/restauracion de la base."),
                FxUtil.acciones(crear, restaurar, exportar, traza));
        VBox cajaTrazas = FxUtil.tarjeta("Trazas (ultimos 200 procesos)", trazas);
        VBox cajaSalvas = FxUtil.tarjeta("Salvas de informacion", salvas);
        VBox.setVgrow(trazas, Priority.ALWAYS);
        VBox.setVgrow(salvas, Priority.ALWAYS);
        VBox centro = new VBox(12, cajaSalvas, cajaTrazas);
        VBox.setVgrow(centro, Priority.ALWAYS);
        raiz.setTop(top);
        raiz.setCenter(centro);
        return raiz;
    }

    public static Parent ayuda(FxContext ctx, FxShell shell) {
        VBox contenido = new VBox(16);
        contenido.setPadding(new Insets(2));
        contenido.getChildren().addAll(FxUtil.h1("Ayuda de Ekonova"),
                FxUtil.muted("Guia rapida de los procesos principales."),
                bloque("Contabilidad",
                        "Registre comprobantes con al menos dos partidas, una cuenta afectable por partida y "
                        + "el mismo total en el debe y el haber. Guarde como borrador o postee al Mayor.",
                        "El balance de comprobacion debe estar cuadrado antes de cerrar el mes."),
                bloque("Cierres",
                        "Cierre primero los modulos operativos del mes. Luego postee todos los comprobantes, "
                        + "emita el Balance General y el Estado de Resultados y cierre las cuentas nominales.",
                        "El cierre anual solo se habilita cuando diciembre esta cerrado, las cuentas nominales "
                        + "estan cerradas y los estados fueron emitidos."),
                bloque("Caja y banco",
                        "Registre cuentas bancarias y sus movimientos. La conciliacion compara el saldo del "
                        + "estado de cuenta con el saldo segun libros.",
                        "Los cobros y pagos registrados en cobros se reflejan automaticamente en el submayor bancario."),
                bloque("Inventarios y facturacion",
                        "Cree un almacen en apertura, registre productos con su existencia inicial y cierre la "
                        + "apertura. Despues use entradas y salidas. La factura descuenta existencias y genera la CxC.",
                        "El costo se calcula por promedio ponderado."),
                bloque("Cobros, activos y nominas",
                        "Registre CxC/CxP y aplique cobros o pagos. Deprecie los activos por mes. Calcule la "
                        + "nomina con los dias trabajados y otros descuentos.",
                        "Las vacaciones se acumulan por trabajador y se consultan en su submayor."),
                bloque("Seguridad y respaldos",
                        "Cambie la clave inicial desde el boton Clave. Cree salvas antes de restauraciones y "
                        + "revise la traza de auditoria.",
                        "Solo un administrador puede restaurar una salva."));
        ScrollPane scroll = new ScrollPane(contenido);
        scroll.setFitToWidth(true);
        scroll.getStyleClass().add("fx-scroll");
        return scroll;
    }

    private static VBox bloque(String titulo, String... parrafos) {
        VBox caja = FxUtil.tarjeta(titulo);
        for (String p : parrafos) {
            Label l = new Label(p);
            l.setWrapText(true);
            l.getStyleClass().add("fx-muted");
            caja.getChildren().add(l);
        }
        return caja;
    }
}
