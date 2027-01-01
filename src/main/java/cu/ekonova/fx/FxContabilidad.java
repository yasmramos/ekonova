package cu.ekonova.fx;

import cu.ekonova.contabilidad.CierreService;
import cu.ekonova.contabilidad.Comprobante;
import cu.ekonova.contabilidad.ComprobanteService;
import cu.ekonova.contabilidad.Cuenta;
import cu.ekonova.contabilidad.MayorService;
import cu.ekonova.contabilidad.Moneda;
import cu.ekonova.contabilidad.Periodo;
import cu.ekonova.fx.viewmodel.AperturaViewModel;
import cu.ekonova.fx.viewmodel.BalanceViewModel;
import cu.ekonova.fx.viewmodel.CierresViewModel;
import cu.ekonova.fx.viewmodel.ComprobantesViewModel;
import cu.ekonova.fx.viewmodel.DatosComprobante;
import cu.ekonova.fx.viewmodel.MayorViewModel;
import javafx.geometry.Insets;
import javafx.scene.Parent;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

/**
 * Pantallas de contabilidad: comprobantes, mayor, balance, apertura y cierres.
 */
public final class FxContabilidad {

    private FxContabilidad() {
    }

    public static Parent comprobantes(FxContext ctx, FxShell shell) {
        BorderPane raiz = new BorderPane();
        raiz.setPadding(new Insets(2));

        ComprobantesViewModel viewModel = new ComprobantesViewModel(ctx.app(), ctx.usuario(),
                ctx.ejercicio(), ctx.mes(), () -> nuevoComprobante(ctx), FxUtil::confirmar, FxUtil.visor());
        FxUtil.mensajes(viewModel);

        TableView<Comprobante> tabla = FxUtil.tabla(
                FxUtil.col("No.", Comprobante::numeroTexto, 90),
                FxUtil.col("Fecha", c -> FxUtil.fechaTexto(c.fecha()), 105),
                FxUtil.col("Tipo", Comprobante::tipo, 130),
                FxUtil.col("Documento", Comprobante::documento, 150),
                FxUtil.col("Descripcion", Comprobante::descripcion, 360),
                FxUtil.col("Moneda", Comprobante::moneda, 80),
                FxUtil.colNum("Debe", c -> FxUtil.money(c.totalDebe()), 120),
                FxUtil.colNum("Haber", c -> FxUtil.money(c.totalHaber()), 120),
                FxUtil.col("Estado", Comprobante::estado, 120));
        tabla.setItems(viewModel.comprobantes());
        viewModel.seleccionadoProperty().bind(tabla.getSelectionModel().selectedItemProperty());
        tabla.setPrefHeight(500);

        ComboBox<Integer> mes = FxUtil.combo(IntStream.rangeClosed(1, 12).boxed().toList());
        mes.setValue(viewModel.mesProperty().get());
        mes.valueProperty().bindBidirectional(viewModel.mesProperty().asObject());
        ComboBox<String> estado = FxUtil.combo(List.of("TODOS", "CUADRADO", "DESCUADRADO", "POSTEADO"));
        estado.setValue(viewModel.estadoProperty().get());
        estado.valueProperty().bindBidirectional(viewModel.estadoProperty());
        TextField filtro = FxUtil.texto("Buscar documento o descripcion");
        filtro.setPrefWidth(300);
        filtro.setText(viewModel.filtroProperty().get());
        filtro.textProperty().bindBidirectional(viewModel.filtroProperty());

        var nuevo = FxUtil.boton("Nuevo comprobante", viewModel.nuevo());
        var ver = FxUtil.botonSec("Ver", viewModel.ver());
        var postear = FxUtil.botonSec("Postear", viewModel.postear());
        var eliminar = FxUtil.botonPeligro("Eliminar", viewModel.eliminar());

        HBox filtros = FxUtil.barra(new Label("Mes"), mes, new Label("Estado"), estado, filtro,
                FxUtil.espacio());
        VBox top = new VBox(8,
                FxUtil.h1("Comprobantes de Operaciones"),
                FxUtil.muted("Partida doble, multimoneda y control de cuadre. Solo los comprobantes posteados pasan al Mayor."),
                filtros, FxUtil.acciones(nuevo, ver, postear, eliminar));
        VBox centro = FxUtil.tarjeta(null, tabla);
        VBox.setVgrow(tabla, Priority.ALWAYS);
        VBox.setVgrow(centro, Priority.ALWAYS);
        raiz.setTop(top);
        raiz.setCenter(centro);
        return raiz;
    }

    private static Optional<DatosComprobante> nuevoComprobante(FxContext ctx) {
        DatePicker fecha = FxUtil.fecha(LocalDate.now());
        List<String> tipos = new ArrayList<>(ComprobanteService.TIPOS);
        tipos.sort(String::compareTo);
        ComboBox<String> tipo = FxUtil.combo(tipos);
        tipo.setValue("OPERACION");
        TextField documento = FxUtil.texto("Documento primario");
        TextField descripcion = FxUtil.texto("Descripcion");
        ComboBox<String> moneda = FxUtil.combo(ctx.app().comprobantes.monedas().stream()
                .map(Moneda::codigo).toList());
        moneda.setValue("CUP");
        FxPartidas partidas = new FxPartidas(ctx.app());

        HBox campos = new HBox(10,
                FxUtil.campo("Fecha", fecha),
                FxUtil.campo("Tipo", tipo),
                FxUtil.campo("Documento", documento),
                FxUtil.campo("Moneda", moneda));
        descripcion.setPrefWidth(700);
        VBox descCampo = FxUtil.campo("Descripcion", descripcion);
        HBox.setHgrow(descCampo, Priority.ALWAYS);
        VBox contenido = new VBox(14, campos, descCampo, partidas);
        contenido.setPrefWidth(1000);

        Dialog<ButtonType> dialogo = new Dialog<>();
        dialogo.setTitle("Nuevo comprobante");
        dialogo.setHeaderText(null);
        dialogo.getDialogPane().setContent(contenido);
        ButtonType guardar = new ButtonType("Guardar", ButtonBar.ButtonData.OK_DONE);
        ButtonType guardarPostear = new ButtonType("Guardar y postear", ButtonBar.ButtonData.OTHER);
        ButtonType cancelar = new ButtonType("Cancelar", ButtonBar.ButtonData.CANCEL_CLOSE);
        dialogo.getDialogPane().getButtonTypes().addAll(cancelar, guardar, guardarPostear);
        if (dialogo.getDialogPane().lookupButton(guardar) != null) {
            ((javafx.scene.control.Button) dialogo.getDialogPane().lookupButton(guardar)).setDefaultButton(false);
        }
        if (dialogo.getDialogPane().lookupButton(guardarPostear) != null) {
            ((javafx.scene.control.Button) dialogo.getDialogPane().lookupButton(guardarPostear)).setDefaultButton(false);
        }
        var css = FxContabilidad.class.getResource("/fx.css");
        if (css != null) {
            dialogo.getDialogPane().getStylesheets().add(css.toExternalForm());
        }
        FxUtil.ventana().ifPresent(dialogo::initOwner);
        Optional<ButtonType> r = dialogo.showAndWait();
        if (r.isEmpty() || r.get() == cancelar) {
            return Optional.empty();
        }
        return Optional.of(new DatosComprobante(fecha.getValue(), tipo.getValue(), documento.getText(),
                descripcion.getText(), moneda.getValue(), partidas.partidas(), r.get() == guardarPostear));
    }

    public static Parent mayor(FxContext ctx, FxShell shell) {
        BorderPane raiz = new BorderPane();
        raiz.setPadding(new Insets(2));
        MayorViewModel viewModel = new MayorViewModel(ctx.app(), ctx.ejercicio(), ctx.mes(), FxUtil.visor());
        FxUtil.mensajes(viewModel);
        ComboBox<Cuenta> cuenta = FxUtil.combo(viewModel.cuentas());
        cuenta.setConverter(FxUtil.cuentaConverter());
        cuenta.setValue(viewModel.cuentaProperty().get());
        cuenta.valueProperty().bindBidirectional(viewModel.cuentaProperty());
        ComboBox<Integer> hasta = FxUtil.combo(IntStream.rangeClosed(1, 12).boxed().toList());
        hasta.setValue(viewModel.hastaProperty().get());
        hasta.valueProperty().bindBidirectional(viewModel.hastaProperty().asObject());

        TableView<MayorService.MesMayor> tabla = FxUtil.tabla(
                FxUtil.col("Mes", m -> String.format("%02d", m.mes()), 100),
                FxUtil.colNum("Debe", m -> FxUtil.money(m.debe()), 180),
                FxUtil.colNum("Haber", m -> FxUtil.money(m.haber()), 180),
                FxUtil.colNum("Saldo", m -> FxUtil.money(m.saldo()), 180));
        tabla.setItems(viewModel.meses());
        Label saldoInicial = new Label();
        Label saldoFinal = new Label();
        saldoInicial.getStyleClass().add("fx-total");
        saldoFinal.getStyleClass().add("fx-total");
        viewModel.resultadoProperty().addListener((o, a, m) -> {
            saldoInicial.setText(m == null ? "" : "Saldo inicial: " + FxUtil.money(m.saldoInicial()));
            saldoFinal.setText(m == null ? "" : "Saldo hasta el mes: " + FxUtil.money(m.saldoHastaFecha()));
        });
        actualizarMayor(saldoInicial, saldoFinal, viewModel.resultadoProperty().get());

        var reporte = FxUtil.botonSec("Ver reporte", viewModel.verReporte());
        VBox top = new VBox(10, FxUtil.h1("Mayor por cuenta"),
                FxUtil.muted("Movimientos posteados del ejercicio " + ctx.ejercicio() + "."),
                FxUtil.barra(new Label("Cuenta"), cuenta, new Label("Hasta mes"), hasta,
                        FxUtil.espacio(), reporte));
        HBox pie = new HBox(20, saldoInicial, saldoFinal);
        pie.setPadding(new Insets(8, 4, 4, 4));
        VBox centro = FxUtil.tarjeta(null, tabla, pie);
        VBox.setVgrow(tabla, Priority.ALWAYS);
        VBox.setVgrow(centro, Priority.ALWAYS);
        raiz.setTop(top);
        raiz.setCenter(centro);
        return raiz;
    }

    public static Parent balance(FxContext ctx, FxShell shell) {
        BorderPane raiz = new BorderPane();
        raiz.setPadding(new Insets(2));
        BalanceViewModel viewModel = new BalanceViewModel(ctx.app(), ctx.ejercicio(), ctx.mes(), FxUtil.visor());
        FxUtil.mensajes(viewModel);
        ComboBox<Integer> mes = FxUtil.combo(IntStream.rangeClosed(1, 12).boxed().toList());
        mes.setValue(viewModel.mesProperty().get());
        mes.valueProperty().bindBidirectional(viewModel.mesProperty().asObject());
        TableView<MayorService.FilaBalance> tabla = FxUtil.tabla(
                FxUtil.col("Cuenta", MayorService.FilaBalance::cuenta, 90),
                FxUtil.col("Nombre", MayorService.FilaBalance::nombre, 330),
                FxUtil.colNum("Saldo inicial", f -> FxUtil.money(f.saldoInicial()), 140),
                FxUtil.colNum("Debe", f -> FxUtil.money(f.debe()), 140),
                FxUtil.colNum("Haber", f -> FxUtil.money(f.haber()), 140),
                FxUtil.colNum("Saldo final", f -> FxUtil.money(f.saldoFinal()), 140));
        tabla.setItems(viewModel.filas());
        Label totales = new Label();
        Label estado = new Label();
        totales.getStyleClass().add("fx-total");
        estado.getStyleClass().add("fx-badge");
        viewModel.balanceProperty().addListener((o, a, b) -> actualizarBalance(totales, estado, b));
        actualizarBalance(totales, estado, viewModel.balanceProperty().get());
        var reporte = FxUtil.botonSec("Ver reporte", viewModel.verReporte());
        VBox top = new VBox(10, FxUtil.h1("Balance de comprobacion"),
                FxUtil.muted("Saldos por cuenta afectable. El balance debe cuadrar antes de cerrar."),
                FxUtil.barra(new Label("Hasta mes"), mes, FxUtil.espacio(), estado, reporte));
        HBox pie = new HBox(16, totales);
        pie.setPadding(new Insets(8, 4, 4, 4));
        VBox centro = FxUtil.tarjeta(null, tabla, pie);
        VBox.setVgrow(tabla, Priority.ALWAYS);
        VBox.setVgrow(centro, Priority.ALWAYS);
        raiz.setTop(top);
        raiz.setCenter(centro);
        return raiz;
    }

    public static Parent apertura(FxContext ctx, FxShell shell) {
        BorderPane raiz = new BorderPane();
        raiz.setPadding(new Insets(2));
        int ejercicio = ctx.ejercicio();
        FxPartidas partidas = new FxPartidas(ctx.app());
        AperturaViewModel viewModel = new AperturaViewModel(ctx.app(), ctx.usuario(), ejercicio,
                partidas::partidas, FxUtil::confirmar, shell);
        FxUtil.mensajes(viewModel);
        VBox top = new VBox(10, FxUtil.h1("Apertura de saldos"),
                FxUtil.muted("Carga inicial del ejercicio " + ejercicio + ". Solo se permite al inicio de la explotacion."));
        raiz.setTop(top);
        if (viewModel.existe()) {
            VBox caja = FxUtil.tarjeta("Apertura registrada",
                    new Label("Estado: " + viewModel.estado()),
                    FxUtil.muted("La apertura del ejercicio ya fue registrada y no puede modificarse desde esta pantalla."));
            raiz.setCenter(caja);
            return raiz;
        }
        var abrir = FxUtil.boton("Registrar apertura", viewModel.registrar());
        VBox centro = FxUtil.tarjeta("Cuentas de apertura", partidas,
                FxUtil.barra(FxUtil.espacio(), abrir));
        VBox.setVgrow(centro, Priority.ALWAYS);
        raiz.setCenter(centro);
        return raiz;
    }

    public static Parent cierres(FxContext ctx, FxShell shell) {
        BorderPane raiz = new BorderPane();
        raiz.setPadding(new Insets(2));
        CierresViewModel viewModel = new CierresViewModel(ctx.app(), ctx.usuario(), ctx.periodo(),
                FxUtil::confirmar, FxUtil.visor(), shell);
        FxUtil.mensajes(viewModel);
        Periodo p = viewModel.periodo();
        CierreService.EstadoCierre e = viewModel.estado();

        HBox tarjetas = new HBox(14,
                dato("PERIODO", p.descripcion(), p.estado(), "fx-stat-green"),
                dato("SIN POSTEAR", String.valueOf(e.comprobantesSinPostear()), "Comprobantes", "fx-stat-amber"),
                dato("CUENTAS NOMINALES", e.nominalesCerradas() ? "Cerradas" : "Abiertas", "Ingresos y gastos",
                        e.nominalesCerradas() ? "fx-stat-green" : "fx-stat-blue"),
                dato("ESTADOS", e.estadosEmitidos() ? "Emitidos" : "Pendientes", "Balance y resultados",
                        e.estadosEmitidos() ? "fx-stat-green" : "fx-stat-blue"));
        for (var n : tarjetas.getChildren()) {
            HBox.setHgrow(n, Priority.ALWAYS);
        }

        var cerrarMes = FxUtil.boton("Cerrar mes", viewModel.cerrarMes());
        var balance = FxUtil.botonSec("Emitir Balance General", viewModel.emitirBalance());
        var resultados = FxUtil.botonSec("Emitir Estado de Resultados", viewModel.emitirResultados());
        var nominales = FxUtil.botonSec("Cerrar cuentas nominales", viewModel.cerrarNominales());
        var anual = FxUtil.botonPeligro("Cerrar ejercicio", viewModel.cerrarAnual());

        VBox cuerpo = new VBox(16,
                FxUtil.tarjeta("Estado del cierre",
                        new Label("Comprobantes sin postear: " + e.comprobantesSinPostear()),
                        new Label("Modulos pendientes: " + (e.modulosPendientes().isEmpty()
                                ? "ninguno" : String.join(", ", e.modulosPendientes()))),
                        FxUtil.muted("El cierre mensual exige comprobantes posteados, modulos cerrados y salva previa."),
                        FxUtil.acciones(cerrarMes, balance, resultados, nominales, anual)),
                FxUtil.tarjeta("Reglas del cierre",
                        FxUtil.muted("1. Cierre los modulos operativos del mes."),
                        FxUtil.muted("2. Postee todos los comprobantes."),
                        FxUtil.muted("3. Emita Balance General y Estado de Resultados."),
                        FxUtil.muted("4. Cierre las cuentas nominales antes del cierre anual.")));
        raiz.setTop(new VBox(10, FxUtil.h1("Cierres y estados financieros"), tarjetas));
        raiz.setCenter(cuerpo);
        return raiz;
    }

    private static void actualizarMayor(Label saldoInicial, Label saldoFinal,
                                        MayorService.MayorCuenta m) {
        saldoInicial.setText(m == null ? "" : "Saldo inicial: " + FxUtil.money(m.saldoInicial()));
        saldoFinal.setText(m == null ? "" : "Saldo hasta el mes: " + FxUtil.money(m.saldoHastaFecha()));
    }

    private static void actualizarBalance(Label totales, Label estado,
                                          MayorService.BalanceComprobacion b) {
        if (b == null) {
            return;
        }
        totales.setText("Debe " + FxUtil.money(b.totalDebe()) + "   ·   Haber "
                + FxUtil.money(b.totalHaber()) + "   ·   Saldo final " + FxUtil.money(b.totalSaldoFinal()));
        estado.setText(b.cuadrado() ? "CUADRADO" : "DESCUADRADO");
        estado.getStyleClass().removeAll("fx-badge-green", "fx-badge-red");
        estado.getStyleClass().add(b.cuadrado() ? "fx-badge-green" : "fx-badge-red");
    }

    private static VBox dato(String etiqueta, String valor, String detalle, String clase) {
        VBox caja = new VBox(3);
        caja.getStyleClass().addAll("fx-stat", clase);
        Label l = new Label(etiqueta);
        l.getStyleClass().add("fx-stat-label");
        Label v = new Label(valor);
        v.getStyleClass().add("fx-stat-value");
        Label d = new Label(detalle);
        d.getStyleClass().add("fx-stat-detail");
        caja.getChildren().addAll(l, v, d);
        return caja;
    }
}
