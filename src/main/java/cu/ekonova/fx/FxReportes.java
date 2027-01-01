package cu.ekonova.fx;

import cu.ekonova.Main;
import cu.ekonova.auditoria.Auditoria;
import cu.ekonova.auditoria.RespaldoService;
import cu.ekonova.contabilidad.Cuenta;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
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

import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Reportes, auditoria, salvas y ayuda. */
public final class FxReportes {

    private static final Map<String, String> REPORTES = new LinkedHashMap<>();

    static {
        REPORTES.put("balance", "Balance General");
        REPORTES.put("resultados", "Estado de Resultados");
        REPORTES.put("comprobacion", "Balance de Comprobacion");
        REPORTES.put("comprobantes", "Edicion de Comprobantes");
        REPORTES.put("listado", "Listado de Comprobantes");
        REPORTES.put("mayor", "Mayor por Cuenta");
        REPORTES.put("inventario", "Inventario de Productos");
        REPORTES.put("vacaciones", "Submayor de Vacaciones");
        REPORTES.put("edades", "Analisis de Edades");
        REPORTES.put("activos", "Consecutivo de Activos");
        REPORTES.put("auditoria", "Traza de Auditoria");
    }

    private FxReportes() {
    }

    public static Parent reportes(FxContext ctx, FxShell shell) {
        BorderPane raiz = new BorderPane();
        raiz.setPadding(new Insets(2));
        ComboBox<String> tipo = FxUtil.combo(REPORTES.keySet().stream().toList());
        tipo.setConverter(new javafx.util.StringConverter<>() {
            @Override
            public String toString(String s) {
                return s == null ? "" : REPORTES.getOrDefault(s, s);
            }

            @Override
            public String fromString(String s) {
                return null;
            }
        });
        tipo.setValue("balance");
        ComboBox<Cuenta> cuenta = FxUtil.cuentaCombo(ctx.app().cuentas.afectables());
        cuenta.getItems().stream().filter(c -> c.codigo().equals("101")).findFirst().ifPresent(cuenta::setValue);
        DatePicker corte = FxUtil.fecha(LocalDate.now());
        TextArea salida = FxUtil.areaTexto("El reporte aparecera aqui.");
        salida.setEditable(false);
        VBox.setVgrow(salida, Priority.ALWAYS);

        Runnable generar = () -> {
            String clave = tipo.getValue();
            String solicitud = "mayor".equals(clave) && cuenta.getValue() != null
                    ? "mayor:" + cuenta.getValue().codigo() : clave;
            FxUtil.ejecutar(() -> salida.setText(Main.imprimirReporte(ctx.app(), solicitud)));
        };
        Button ver = FxUtil.boton("Generar reporte", generar);
        Button guardar = FxUtil.botonSec("Guardar en archivo", () -> {
            if (salida.getText() == null || salida.getText().isBlank()) {
                FxUtil.info("Genere un reporte antes de guardar.");
                return;
            }
            FxUtil.ejecutar(() -> {
                try {
                    Path dir = ctx.app().config.rutaReportes();
                    Files.createDirectories(dir);
                    Path archivo = dir.resolve("reporte-" + tipo.getValue() + "-"
                            + LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE) + ".txt");
                    Files.writeString(archivo, salida.getText(), StandardCharsets.UTF_8);
                    FxUtil.info("Reporte guardado en:\n" + archivo);
                } catch (java.io.IOException e) {
                    throw new UncheckedIOException(e);
                }
            });
        });
        Button imprimir = FxUtil.botonSec("Imprimir", () -> FxUtil.info(
                "Use el dialogo de impresion del sistema desde el archivo guardado."));

        HBox parametros = FxUtil.barra(new Label("Reporte"), tipo,
                new Label("Cuenta (mayor)"), cuenta, new Label("Corte"), corte, FxUtil.espacio());
        var acciones = FxUtil.acciones(ver, guardar, imprimir);
        VBox centro = FxUtil.tarjeta(null, salida);
        VBox.setVgrow(centro, Priority.ALWAYS);
        raiz.setTop(new VBox(10, FxUtil.h1("Reportes"),
                FxUtil.muted("Estados financieros y listados reglamentarios en formato tabular."), parametros,
                acciones));
        raiz.setCenter(centro);
        generar.run();
        return raiz;
    }

    public static Parent auditoria(FxContext ctx, FxShell shell) {
        BorderPane raiz = new BorderPane();
        raiz.setPadding(new Insets(2));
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
        Runnable cargar = () -> {
            trazas.getItems().setAll(ctx.app().auditoria.listar(200));
            salvas.getItems().setAll(ctx.app().respaldos.historial());
        };
        Button crear = FxUtil.boton("Crear salva", () -> FxUtil.ejecutar(() -> {
            var ruta = ctx.app().respaldos.salvar(ctx.usuario(), "MANUAL");
            FxUtil.info("Salva creada en:\n" + ruta);
            cargar.run();
        }));
        Button restaurar = FxUtil.botonPeligro("Restaurar", () -> {
            RespaldoService.RegistroSalva s = salvas.getSelectionModel().getSelectedItem();
            if (s == null) {
                FxUtil.info("Seleccione una salva.");
                return;
            }
            if (!FxUtil.confirmar("Restaurar la base desde esta salva?\n" + s.ruta()
                    + "\nSe reemplazaran los datos actuales.")) {
                return;
            }
            FxUtil.ejecutar(() -> {
                ctx.app().respaldos.restaurar(ctx.usuario(), Path.of(s.ruta()));
                FxUtil.info("Base restaurada desde " + s.ruta());
                shell.recargar();
            });
        });
        Button exportar = FxUtil.botonSec("Exportar CSV", () -> FxUtil.ejecutar(() -> {
            Path dir = ctx.app().config.datos().resolve("csv");
            var archivos = ctx.app().respaldos.exportarCsv(dir);
            FxUtil.info("Exportados " + archivos.size() + " archivos en:\n" + dir);
        }));
        Button traza = FxUtil.botonSec("Reporte de trazas", () -> {
            StringBuilder sb = new StringBuilder("AUDITORIA\n\n");
            for (Auditoria.Registro r : trazas.getItems()) {
                sb.append(r.fecha()).append("  ").append(r.usuario()).append("  ")
                        .append(r.proceso()).append("  ").append(r.detalle()).append('\n');
            }
            FxUtil.texto("Traza de auditoria", sb.toString());
        });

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
        cargar.run();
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
