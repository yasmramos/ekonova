package cu.ekonova.fx;

import cu.ekonova.activos.ActivosService;
import cu.ekonova.caja.CajaService;
import cu.ekonova.cobros.CobrosService;
import cu.ekonova.contabilidad.Cuenta;
import cu.ekonova.facturacion.FacturacionService;
import cu.ekonova.inventario.InventarioService;
import cu.ekonova.nomina.NominaService;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

/** Pantallas de los modulos operativos. */
public final class FxModulos {

    private FxModulos() {
    }

    private static <T> StringConverter<T> converter(java.util.function.Function<T, String> texto) {
        return new StringConverter<>() {
            @Override
            public String toString(T valor) {
                return valor == null ? "" : texto.apply(valor);
            }

            @Override
            public T fromString(String s) {
                return null;
            }
        };
    }

    private static void dialogo(String titulo, VBox contenido, String ok, Runnable accion) {
        Dialog<ButtonType> d = new Dialog<>();
        d.setTitle(titulo);
        d.setHeaderText(null);
        d.getDialogPane().setContent(contenido);
        ButtonType aceptar = new ButtonType(ok, ButtonBar.ButtonData.OK_DONE);
        d.getDialogPane().getButtonTypes().addAll(ButtonType.CANCEL, aceptar);
        var css = FxModulos.class.getResource("/fx.css");
        if (css != null) {
            d.getDialogPane().getStylesheets().add(css.toExternalForm());
        }
        FxUtil.ventana().ifPresent(d::initOwner);
        if (d.showAndWait().filter(b -> b == aceptar).isPresent()) {
            FxUtil.ejecutar(accion);
        }
    }

    // ------------------------------------------------------------------ caja

    public static Parent caja(FxContext ctx, FxShell shell) {
        BorderPane raiz = new BorderPane();
        raiz.setPadding(new Insets(2));
        ComboBox<CajaService.CuentaBanco> cuentas = FxUtil.combo(ctx.app().caja.cuentas());
        cuentas.setConverter(converter(c -> c.banco() + " " + c.numero() + " (" + c.moneda() + ")"));
        if (!cuentas.getItems().isEmpty()) {
            cuentas.setValue(cuentas.getItems().get(0));
        }
        TableView<CajaService.MovimientoBanco> tabla = FxUtil.tabla(
                FxUtil.col("Fecha", m -> FxUtil.fechaTexto(m.fecha()), 110),
                FxUtil.col("Referencia", CajaService.MovimientoBanco::referencia, 150),
                FxUtil.col("Descripcion", CajaService.MovimientoBanco::descripcion, 380),
                FxUtil.col("Tipo", CajaService.MovimientoBanco::tipo, 100),
                FxUtil.colNum("Importe", m -> FxUtil.money(m.importe()), 140),
                FxUtil.col("Conciliado", m -> m.conciliado() ? "Si" : "No", 100));

        Runnable cargar = () -> {
            CajaService.CuentaBanco c = cuentas.getValue();
            if (c == null) {
                tabla.getItems().clear();
                return;
            }
            tabla.getItems().setAll(ctx.app().caja.movimientos(c.id(),
                    ctx.periodo().inicio(), ctx.periodo().fin()));
        };
        cuentas.valueProperty().addListener((o, a, b) -> cargar.run());

        var nueva = FxUtil.boton("Nueva cuenta", () -> nuevaCuenta(ctx, shell));
        var movimiento = FxUtil.boton("Registrar movimiento", () -> {
            if (cuentas.getValue() == null) {
                FxUtil.info("Seleccione una cuenta bancaria.");
                return;
            }
            nuevoMovimiento(ctx, cuentas.getValue(), cargar);
        });
        var conciliar = FxUtil.botonSec("Conciliar", () -> {
            if (cuentas.getValue() == null) {
                FxUtil.info("Seleccione una cuenta bancaria.");
                return;
            }
            conciliar(ctx, cuentas.getValue(), cargar);
        });
        var flujo = FxUtil.botonSec("Flujo de caja", () -> FxUtil.reporte("Flujo de caja",
                ctx.app().caja.flujoCaja(ctx.periodo().inicio(), ctx.periodo().fin())));

        VBox top = new VBox(10, FxUtil.h1("Efectivo, caja y banco"),
                FxUtil.muted("Cuentas bancarias, movimientos, conciliacion y flujo del periodo."),
                FxUtil.barra(new Label("Cuenta"), cuentas, FxUtil.espacio()),
                FxUtil.acciones(nueva, movimiento, conciliar, flujo));
        VBox centro = FxUtil.tarjeta("Movimientos de efectivo", tabla);
        VBox.setVgrow(tabla, Priority.ALWAYS);
        VBox.setVgrow(centro, Priority.ALWAYS);
        raiz.setTop(top);
        raiz.setCenter(centro);
        cargar.run();
        return raiz;
    }

    private static void nuevaCuenta(FxContext ctx, FxShell shell) {
        TextField banco = FxUtil.texto("Banco");
        TextField numero = FxUtil.texto("Numero de cuenta");
        ComboBox<String> moneda = FxUtil.combo(List.of("CUP", "USD", "MLC"));
        moneda.setValue("CUP");
        ComboBox<Cuenta> cuenta = FxUtil.cuentaCombo(ctx.app().cuentas.afectables());
        cuenta.getItems().stream().filter(c -> c.codigo().equals("102")).findFirst().ifPresent(cuenta::setValue);
        TextField saldo = FxUtil.texto("0.00");
        VBox caja = new VBox(10, FxUtil.campo("Banco", banco), FxUtil.campo("Numero", numero),
                FxUtil.campo("Moneda", moneda), FxUtil.campo("Cuenta contable", cuenta),
                FxUtil.campo("Saldo inicial", saldo));
        caja.setPrefWidth(430);
        dialogo("Nueva cuenta bancaria", caja, "Crear", () -> {
            ctx.app().caja.crearCuenta(ctx.usuario(), banco.getText(), numero.getText(), moneda.getValue(),
                    cuenta.getValue().codigo(), FxUtil.decimal(saldo.getText()));
            shell.recargar();
        });
    }

    private static void nuevoMovimiento(FxContext ctx, CajaService.CuentaBanco cuenta, Runnable cargar) {
        DatePicker fecha = FxUtil.fecha(LocalDate.now());
        TextField referencia = FxUtil.texto("Referencia");
        TextField descripcion = FxUtil.texto("Descripcion");
        ComboBox<String> tipo = FxUtil.combo(List.of("INGRESO", "EGRESO"));
        tipo.setValue("INGRESO");
        TextField importe = FxUtil.texto("0.00");
        ComboBox<Cuenta> contrapartida = FxUtil.cuentaCombo(ctx.app().cuentas.afectables());
        VBox caja = new VBox(10, FxUtil.campo("Fecha", fecha), FxUtil.campo("Referencia", referencia),
                FxUtil.campo("Descripcion", descripcion), FxUtil.campo("Tipo", tipo),
                FxUtil.campo("Importe", importe), FxUtil.campo("Contrapartida", contrapartida));
        caja.setPrefWidth(440);
        dialogo("Registrar movimiento", caja, "Registrar", () -> {
            ctx.app().caja.registrarMovimiento(ctx.usuario(), cuenta.id(), fecha.getValue(),
                    referencia.getText(), descripcion.getText(), tipo.getValue(),
                    FxUtil.decimal(importe.getText()), contrapartida.getValue().codigo());
            cargar.run();
        });
    }

    private static void conciliar(FxContext ctx, CajaService.CuentaBanco cuenta, Runnable cargar) {
        List<CajaService.MovimientoBanco> pendientes = ctx.app().caja.movimientos(cuenta.id(),
                        ctx.periodo().inicio(), ctx.periodo().fin()).stream()
                .filter(m -> !m.conciliado()).toList();
        VBox lista = new VBox(6);
        List<CheckBox> checks = new ArrayList<>();
        for (CajaService.MovimientoBanco m : pendientes) {
            CheckBox c = new CheckBox(m.fecha() + "  " + m.referencia() + "  " + m.tipo() + "  "
                    + FxUtil.money(m.importe()));
            c.setUserData(m.id());
            checks.add(c);
            lista.getChildren().add(c);
        }
        if (pendientes.isEmpty()) {
            FxUtil.info("No hay movimientos pendientes de conciliar.");
            return;
        }
        ScrollPane scroll = new ScrollPane(lista);
        scroll.setFitToWidth(true);
        scroll.setPrefHeight(240);
        TextField saldo = FxUtil.texto("Saldo segun estado de cuenta");
        VBox caja = new VBox(10, FxUtil.muted("Marque los movimientos que aparecen en el estado de cuenta."),
                scroll, FxUtil.campo("Saldo del banco", saldo));
        caja.setPrefWidth(620);
        dialogo("Conciliacion bancaria", caja, "Conciliar", () -> {
            List<Long> ids = checks.stream().filter(CheckBox::isSelected)
                    .map(c -> (Long) c.getUserData()).toList();
            CajaService.Conciliacion r = ctx.app().caja.conciliar(ctx.usuario(), cuenta.id(),
                    LocalDate.now(), FxUtil.decimal(saldo.getText()), ids);
            FxUtil.info("Conciliacion " + r.estado() + "\nBanco: " + FxUtil.money(r.saldoBanco())
                    + "\nLibros: " + FxUtil.money(r.saldoLibros()));
            cargar.run();
        });
    }

    // ------------------------------------------------------------ inventario

    public static Parent inventario(FxContext ctx, FxShell shell) {
        BorderPane raiz = new BorderPane();
        raiz.setPadding(new Insets(2));
        TableView<InventarioService.Producto> tabla = FxUtil.tabla(
                FxUtil.col("Codigo", InventarioService.Producto::codigo, 100),
                FxUtil.col("Producto", InventarioService.Producto::nombre, 330),
                FxUtil.col("Almacen", InventarioService.Producto::almacen, 100),
                FxUtil.col("Unidad", InventarioService.Producto::unidad, 80),
                FxUtil.colNum("Existencia", p -> p.existencia().toPlainString(), 110),
                FxUtil.colNum("Precio", p -> FxUtil.money(p.precioUnitario()), 120),
                FxUtil.colNum("Importe", p -> FxUtil.money(p.importe()), 140));
        Runnable cargar = () -> tabla.getItems().setAll(ctx.app().inventario.productos());

        var almacen = FxUtil.boton("Nuevo almacen", () -> {
            TextField codigo = FxUtil.texto("Codigo");
            TextField nombre = FxUtil.texto("Nombre");
            VBox caja = new VBox(10, FxUtil.campo("Codigo", codigo), FxUtil.campo("Nombre", nombre));
            caja.setPrefWidth(420);
            dialogo("Nuevo almacen", caja, "Crear", () -> {
                ctx.app().inventario.crearAlmacen(ctx.usuario(), codigo.getText(), nombre.getText());
                shell.recargar();
            });
        });
        var producto = FxUtil.boton("Nuevo producto", () -> nuevoProducto(ctx, shell));
        var movimiento = FxUtil.boton("Registrar movimiento", () -> movimientoInventario(ctx, cargar));
        var cerrarApertura = FxUtil.botonSec("Cerrar apertura de almacen", () -> {
            List<InventarioService.Almacen> abiertos = ctx.app().inventario.almacenes().stream()
                    .filter(a -> "EN_APERTURA".equals(a.estado())).toList();
            if (abiertos.isEmpty()) {
                FxUtil.info("No hay almacenes en apertura.");
                return;
            }
            ComboBox<InventarioService.Almacen> combo = FxUtil.combo(abiertos);
            combo.setConverter(converter(a -> a.codigo() + " - " + a.nombre()));
            combo.setValue(abiertos.get(0));
            VBox caja = new VBox(10, FxUtil.campo("Almacen", combo));
            caja.setPrefWidth(420);
            dialogo("Cerrar apertura", caja, "Cerrar", () -> {
                ctx.app().inventario.cerrarAperturaAlmacen(ctx.usuario(), combo.getValue().codigo());
                shell.recargar();
            });
        });
        var reporte = FxUtil.botonSec("Reporte de productos", () -> FxUtil.reporte("Inventario",
                ctx.app().inventario.reporteProductos()));
        var saldos = FxUtil.botonSec("Saldos", () -> FxUtil.reporte("Saldos de inventario",
                ctx.app().inventario.reporteSaldos()));

        VBox top = new VBox(10, FxUtil.h1("Inventarios"),
                FxUtil.muted("Almacenes, productos, existencias por costo promedio y movimientos."),
                FxUtil.acciones(almacen, producto, movimiento, cerrarApertura, reporte, saldos));
        VBox centro = FxUtil.tarjeta(null, tabla);
        VBox.setVgrow(tabla, Priority.ALWAYS);
        VBox.setVgrow(centro, Priority.ALWAYS);
        raiz.setTop(top);
        raiz.setCenter(centro);
        cargar.run();
        return raiz;
    }

    private static void nuevoProducto(FxContext ctx, FxShell shell) {
        List<InventarioService.Almacen> abiertos = ctx.app().inventario.almacenes().stream()
                .filter(a -> "EN_APERTURA".equals(a.estado())).toList();
        if (abiertos.isEmpty()) {
            FxUtil.info("Cree un almacen nuevo para registrar productos en apertura.");
            return;
        }
        TextField codigo = FxUtil.texto("Codigo");
        TextField nombre = FxUtil.texto("Nombre");
        TextField unidad = FxUtil.texto("Unidad");
        unidad.setText("UM");
        ComboBox<InventarioService.Almacen> almacen = FxUtil.combo(abiertos);
        almacen.setConverter(converter(a -> a.codigo() + " - " + a.nombre()));
        almacen.setValue(abiertos.get(0));
        ComboBox<Cuenta> cuenta = FxUtil.cuentaCombo(ctx.app().cuentas.afectables());
        cuenta.getItems().stream().filter(c -> c.codigo().equals("111")).findFirst().ifPresent(cuenta::setValue);
        TextField cantidad = FxUtil.texto("0");
        TextField importe = FxUtil.texto("0.00");
        VBox caja = new VBox(10, FxUtil.campo("Codigo", codigo), FxUtil.campo("Nombre", nombre),
                FxUtil.campo("Unidad", unidad), FxUtil.campo("Almacen en apertura", almacen),
                FxUtil.campo("Cuenta de inventario", cuenta), FxUtil.campo("Existencia inicial", cantidad),
                FxUtil.campo("Importe inicial", importe));
        caja.setPrefWidth(440);
        dialogo("Nuevo producto", caja, "Crear", () -> {
            ctx.app().inventario.crearProducto(ctx.usuario(), codigo.getText(), nombre.getText(),
                    unidad.getText(), almacen.getValue().codigo(), cuenta.getValue().codigo());
            ctx.app().inventario.abrirProducto(ctx.usuario(), codigo.getText(),
                    FxUtil.decimal(cantidad.getText()), FxUtil.decimal(importe.getText()));
            shell.recargar();
        });
    }

    private static void movimientoInventario(FxContext ctx, Runnable cargar) {
        List<InventarioService.Producto> productos = ctx.app().inventario.productos();
        if (productos.isEmpty()) {
            FxUtil.info("No hay productos registrados.");
            return;
        }
        ComboBox<InventarioService.Producto> producto = FxUtil.combo(productos);
        producto.setConverter(converter(p -> p.codigo() + " - " + p.nombre() + " (" + p.existencia() + ")"));
        producto.setValue(productos.get(0));
        ComboBox<String> tipo = FxUtil.combo(List.of("ENTRADA", "SALIDA"));
        tipo.setValue("ENTRADA");
        DatePicker fecha = FxUtil.fecha(LocalDate.now());
        TextField documento = FxUtil.texto("Documento");
        TextField cantidad = FxUtil.texto("0");
        TextField importe = FxUtil.texto("0.00");
        ComboBox<Cuenta> contrapartida = FxUtil.cuentaCombo(ctx.app().cuentas.afectables());
        contrapartida.getItems().stream().filter(c -> c.codigo().equals("202")).findFirst()
                .ifPresent(contrapartida::setValue);
        VBox caja = new VBox(10, FxUtil.campo("Producto", producto), FxUtil.campo("Tipo", tipo),
                FxUtil.campo("Fecha", fecha), FxUtil.campo("Documento", documento),
                FxUtil.campo("Cantidad", cantidad), FxUtil.campo("Importe (entrada)", importe),
                FxUtil.campo("Contrapartida", contrapartida));
        caja.setPrefWidth(460);
        dialogo("Movimiento de inventario", caja, "Registrar", () -> {
            InventarioService.Producto p = producto.getValue();
            var lote = ctx.app().inventario.capturarLote(ctx.usuario(), tipo.getValue(), fecha.getValue(),
                    List.of(new InventarioService.EntradaMovimiento(p.almacen(), p.codigo(), documento.getText(),
                            1, FxUtil.decimal(cantidad.getText()), FxUtil.decimal(importe.getText()), null,
                            null, contrapartida.getValue().codigo())));
            ctx.app().inventario.postearLote(ctx.usuario(), lote);
            FxUtil.info("Movimiento posteado correctamente.");
            cargar.run();
        });
    }

    // ------------------------------------------------------------ facturacion

    public static Parent facturacion(FxContext ctx, FxShell shell) {
        BorderPane raiz = new BorderPane();
        raiz.setPadding(new Insets(2));
        TableView<FacturacionService.Factura> facturas = FxUtil.tabla(
                FxUtil.col("No.", f -> String.valueOf(f.numero()), 70),
                FxUtil.col("Cliente", FacturacionService.Factura::cliente, 100),
                FxUtil.col("Fecha", f -> FxUtil.fechaTexto(f.fecha()), 100),
                FxUtil.col("Vence", f -> FxUtil.fechaTexto(f.vencimiento()), 100),
                FxUtil.colNum("Subtotal", f -> FxUtil.money(f.subtotal()), 120),
                FxUtil.colNum("Descuento", f -> FxUtil.money(f.descuento()), 120),
                FxUtil.colNum("Total", f -> FxUtil.money(f.total()), 130),
                FxUtil.col("Estado", FacturacionService.Factura::estado, 100));
        TableView<FacturacionService.Pedido> pedidos = FxUtil.tabla(
                FxUtil.col("No.", p -> String.valueOf(p.numero()), 70),
                FxUtil.col("Cliente", FacturacionService.Pedido::cliente, 120),
                FxUtil.col("Fecha", p -> FxUtil.fechaTexto(p.fecha()), 110),
                FxUtil.col("Estado", FacturacionService.Pedido::estado, 110),
                FxUtil.colNum("Total", p -> FxUtil.money(p.total()), 130));
        Runnable cargar = () -> {
            facturas.getItems().setAll(ctx.app().facturacion.facturas(ctx.periodo().inicio(),
                    ctx.periodo().fin(), null));
            pedidos.getItems().setAll(ctx.app().facturacion.pedidosPendientes());
        };
        var nueva = FxUtil.boton("Emitir factura", () -> nuevaFactura(ctx, shell));
        var pedido = FxUtil.botonSec("Nuevo pedido", () -> nuevoPedido(ctx, shell));
        var facturarPedido = FxUtil.botonSec("Facturar pedido", () -> {
            FacturacionService.Pedido p = pedidos.getSelectionModel().getSelectedItem();
            if (p == null) {
                FxUtil.info("Seleccione un pedido pendiente.");
                return;
            }
            FxUtil.ejecutar(() -> {
                var f = ctx.app().facturacion.facturarPedido(ctx.usuario(), p.id(), LocalDate.now(),
                        LocalDate.now().plusDays(30));
                FxUtil.info("Pedido facturado como factura " + f.numero() + ".");
                shell.recargar();
            });
        });
        var cancelar = FxUtil.botonPeligro("Cancelar factura", () -> {
            FacturacionService.Factura f = facturas.getSelectionModel().getSelectedItem();
            if (f == null) {
                FxUtil.info("Seleccione una factura.");
                return;
            }
            Optional<String> motivo = FxUtil.pedirTexto("Cancelar factura", "Motivo de la cancelacion", "");
            if (motivo.isEmpty()) {
                return;
            }
            FxUtil.ejecutar(() -> {
                ctx.app().facturacion.cancelar(ctx.usuario(), f.id(), motivo.get());
                shell.recargar();
            });
        });
        var vencimientos = FxUtil.botonSec("Vencimientos", () -> FxUtil.reporte("Vencimientos",
                ctx.app().facturacion.reporteVencimientos(LocalDate.now())));
        var relacion = FxUtil.botonSec("Relacion de facturas", () -> FxUtil.reporte("Facturas",
                ctx.app().facturacion.reporteFacturas(ctx.periodo().inicio(), ctx.periodo().fin(), null)));

        VBox top = new VBox(10, FxUtil.h1("Facturacion"),
                FxUtil.muted("Facturas, pedidos y control de vencimientos."),
                FxUtil.acciones(nueva, pedido, facturarPedido, cancelar, vencimientos, relacion));
        VBox cajaFacturas = FxUtil.tarjeta("Facturas del periodo", facturas);
        VBox cajaPedidos = FxUtil.tarjeta("Pedidos pendientes", pedidos);
        VBox.setVgrow(facturas, Priority.ALWAYS);
        VBox.setVgrow(pedidos, Priority.ALWAYS);
        VBox centro = new VBox(12, cajaFacturas, cajaPedidos);
        VBox.setVgrow(centro, Priority.ALWAYS);
        raiz.setTop(top);
        raiz.setCenter(centro);
        cargar.run();
        return raiz;
    }

    private static void nuevaFactura(FxContext ctx, FxShell shell) {
        List<CobrosService.Tercero> clientes = ctx.app().cobros.terceros("CLIENTE");
        if (clientes.isEmpty()) {
            FxUtil.info("No hay clientes registrados.");
            return;
        }
        ComboBox<CobrosService.Tercero> cliente = FxUtil.combo(clientes);
        cliente.setConverter(converter(t -> t.codigo() + " - " + t.nombre()));
        cliente.setValue(clientes.get(0));
        DatePicker fecha = FxUtil.fecha(LocalDate.now());
        DatePicker vencimiento = FxUtil.fecha(LocalDate.now().plusDays(30));
        TextField descuento = FxUtil.texto("0");
        LineasEditor lineas = new LineasEditor(ctx);
        VBox caja = new VBox(12, new HBox(10, FxUtil.campo("Cliente", cliente), FxUtil.campo("Fecha", fecha),
                FxUtil.campo("Vencimiento", vencimiento), FxUtil.campo("Descuento %", descuento)),
                lineas);
        caja.setPrefWidth(980);
        dialogo("Emitir factura", caja, "Emitir", () -> {
            var f = ctx.app().facturacion.emitir(ctx.usuario(), cliente.getValue().codigo(), fecha.getValue(),
                    vencimiento.getValue(), lineas.lineas(), FxUtil.decimal(descuento.getText()));
            FxUtil.info("Factura " + f.numero() + " emitida por " + FxUtil.money(f.total()) + " CUP.");
            shell.recargar();
        });
    }

    private static void nuevoPedido(FxContext ctx, FxShell shell) {
        List<CobrosService.Tercero> clientes = ctx.app().cobros.terceros("CLIENTE");
        if (clientes.isEmpty()) {
            FxUtil.info("No hay clientes registrados.");
            return;
        }
        ComboBox<CobrosService.Tercero> cliente = FxUtil.combo(clientes);
        cliente.setConverter(converter(t -> t.codigo() + " - " + t.nombre()));
        cliente.setValue(clientes.get(0));
        DatePicker fecha = FxUtil.fecha(LocalDate.now());
        LineasEditor lineas = new LineasEditor(ctx);
        VBox caja = new VBox(12, new HBox(10, FxUtil.campo("Cliente", cliente), FxUtil.campo("Fecha", fecha)),
                lineas);
        caja.setPrefWidth(980);
        dialogo("Nuevo pedido", caja, "Crear", () -> {
            long id = ctx.app().facturacion.crearPedido(ctx.usuario(), cliente.getValue().codigo(),
                    fecha.getValue(), lineas.lineas());
            FxUtil.info("Pedido " + id + " creado.");
            shell.recargar();
        });
    }

    
    // ------------------------------------------------------------ cobros

    public static Parent cobros(FxContext ctx, FxShell shell) {
        BorderPane raiz = new BorderPane();
        raiz.setPadding(new Insets(2));
        ComboBox<String> tipo = FxUtil.combo(List.of("CXC", "CXP"));
        tipo.setValue("CXC");
        CheckBox pendientes = new CheckBox("Solo pendientes");
        pendientes.setSelected(true);
        TableView<CobrosService.Documento> tabla = FxUtil.tabla(
                FxUtil.col("Tipo", CobrosService.Documento::tipo, 70),
                FxUtil.col("Tercero", CobrosService.Documento::tercero, 110),
                FxUtil.col("Documento", CobrosService.Documento::documento, 150),
                FxUtil.col("Fecha", d -> FxUtil.fechaTexto(d.fecha()), 100),
                FxUtil.col("Vence", d -> FxUtil.fechaTexto(d.vencimiento()), 100),
                FxUtil.colNum("Importe", d -> FxUtil.money(d.importe()), 120),
                FxUtil.colNum("Pendiente", d -> FxUtil.money(d.pendiente()), 120),
                FxUtil.col("Moneda", CobrosService.Documento::moneda, 80));
        Runnable cargar = () -> tabla.getItems().setAll(ctx.app().cobros.documentos(tipo.getValue(), null,
                pendientes.isSelected()));
        tipo.valueProperty().addListener((o, a, b) -> cargar.run());
        pendientes.selectedProperty().addListener((o, a, b) -> cargar.run());

        var cxc = FxUtil.boton("Nueva CxC", () -> nuevoDocumento(ctx, shell, "CXC"));
        var cxp = FxUtil.boton("Nueva CxP", () -> nuevoDocumento(ctx, shell, "CXP"));
        var cobrar = FxUtil.boton("Cobrar / Pagar", () -> {
            CobrosService.Documento d = tabla.getSelectionModel().getSelectedItem();
            if (d == null) {
                FxUtil.info("Seleccione un documento.");
                return;
            }
            cobrarPagar(ctx, d, shell);
        });
        var edades = FxUtil.botonSec("Analisis de edades", () -> FxUtil.reporte("Edades",
                ctx.app().cobros.reporteEdades(tipo.getValue(), LocalDate.now())));
        var submayor = FxUtil.botonSec("Submayor", () -> {
            CobrosService.Documento d = tabla.getSelectionModel().getSelectedItem();
            if (d == null) {
                FxUtil.info("Seleccione un documento.");
                return;
            }
            FxUtil.reporte("Submayor de " + d.tercero(), ctx.app().cobros.submayor(d.tercero()));
        });
        var registro = FxUtil.botonSec("Registro de operaciones", () -> FxUtil.reporte("Operaciones",
                ctx.app().cobros.registroOperaciones(tipo.getValue(), ctx.periodo().inicio(), ctx.periodo().fin())));

        VBox top = new VBox(10, FxUtil.h1("Cobros y pagos"),
                FxUtil.muted("Cuentas por cobrar y por pagar, aplicaciones y analisis de antiguedad."),
                FxUtil.barra(new Label("Tipo"), tipo, pendientes, FxUtil.espacio()),
                FxUtil.acciones(cxc, cxp, cobrar, edades, submayor, registro));
        VBox centro = FxUtil.tarjeta("Documentos", tabla);
        VBox.setVgrow(tabla, Priority.ALWAYS);
        VBox.setVgrow(centro, Priority.ALWAYS);
        raiz.setTop(top);
        raiz.setCenter(centro);
        cargar.run();
        return raiz;
    }

    private static void nuevoDocumento(FxContext ctx, FxShell shell, String tipo) {
        List<CobrosService.Tercero> terceros = ctx.app().cobros.terceros("CXC".equals(tipo) ? "CLIENTE" : "PROVEEDOR");
        if (terceros.isEmpty()) {
            FxUtil.info("No hay terceros registrados para " + tipo + ".");
            return;
        }
        ComboBox<CobrosService.Tercero> tercero = FxUtil.combo(terceros);
        tercero.setConverter(converter(t -> t.codigo() + " - " + t.nombre()));
        tercero.setValue(terceros.get(0));
        TextField documento = FxUtil.texto("Documento");
        DatePicker fecha = FxUtil.fecha(LocalDate.now());
        DatePicker vencimiento = FxUtil.fecha(LocalDate.now().plusDays(30));
        TextField importe = FxUtil.texto("0.00");
        ComboBox<String> moneda = FxUtil.combo(List.of("CUP", "USD", "MLC"));
        moneda.setValue("CUP");
        ComboBox<Cuenta> gasto = FxUtil.cuentaCombo(ctx.app().cuentas.afectables());
        gasto.getItems().stream().filter(c -> c.codigo().equals("503")).findFirst().ifPresent(gasto::setValue);
        VBox caja = new VBox(10, FxUtil.campo("Tercero", tercero), FxUtil.campo("Documento", documento),
                FxUtil.campo("Fecha", fecha), FxUtil.campo("Vencimiento", vencimiento),
                FxUtil.campo("Importe", importe), FxUtil.campo("Moneda", moneda));
        if ("CXP".equals(tipo)) {
            caja.getChildren().add(FxUtil.campo("Cuenta de gasto", gasto));
        }
        caja.setPrefWidth(440);
        dialogo("Nueva " + tipo, caja, "Registrar", () -> {
            if ("CXC".equals(tipo)) {
                ctx.app().cobros.registrarCxC(ctx.usuario(), tercero.getValue().codigo(), documento.getText(),
                        fecha.getValue(), vencimiento.getValue(), FxUtil.decimal(importe.getText()),
                        moneda.getValue());
            } else {
                ctx.app().cobros.registrarCxP(ctx.usuario(), tercero.getValue().codigo(), documento.getText(),
                        fecha.getValue(), vencimiento.getValue(), FxUtil.decimal(importe.getText()),
                        moneda.getValue(), gasto.getValue().codigo());
            }
            shell.recargar();
        });
    }

    private static void cobrarPagar(FxContext ctx, CobrosService.Documento d, FxShell shell) {
        List<CajaService.CuentaBanco> bancos = ctx.app().caja.cuentas();
        if (bancos.isEmpty()) {
            FxUtil.info("Registre una cuenta bancaria antes de cobrar o pagar.");
            return;
        }
        ComboBox<CajaService.CuentaBanco> banco = FxUtil.combo(bancos);
        banco.setConverter(converter(c -> c.banco() + " " + c.numero()));
        banco.setValue(bancos.get(0));
        DatePicker fecha = FxUtil.fecha(LocalDate.now());
        TextField importe = FxUtil.texto("0.00");
        importe.setText(d.pendiente().toPlainString());
        VBox caja = new VBox(10, FxUtil.muted("Documento " + d.documento() + " de " + d.tercero()
                        + " con pendiente " + FxUtil.money(d.pendiente())),
                FxUtil.campo("Cuenta de banco", banco), FxUtil.campo("Fecha", fecha),
                FxUtil.campo("Importe", importe));
        caja.setPrefWidth(440);
        dialogo("CXC".equals(d.tipo()) ? "Registrar cobro" : "Registrar pago", caja, "Aplicar", () -> {
            BigDecimal valor = FxUtil.decimal(importe.getText());
            var aplicacion = List.of(new CobrosService.Aplicacion(d.id(), valor));
            if ("CXC".equals(d.tipo())) {
                ctx.app().cobros.cobrar(ctx.usuario(), d.tercero(), d.documento(), fecha.getValue(), valor,
                        banco.getValue().cuentaContable(), aplicacion);
            } else {
                ctx.app().cobros.pagar(ctx.usuario(), d.tercero(), d.documento(), fecha.getValue(), valor,
                        banco.getValue().cuentaContable(), aplicacion);
            }
            FxUtil.info("Operacion registrada correctamente.");
            shell.recargar();
        });
    }

    // ------------------------------------------------------------ activos

    public static Parent activos(FxContext ctx, FxShell shell) {
        BorderPane raiz = new BorderPane();
        raiz.setPadding(new Insets(2));
        TableView<ActivosService.Activo> tabla = FxUtil.tabla(
                FxUtil.col("Inventario", ActivosService.Activo::inventario, 110),
                FxUtil.col("Descripcion", ActivosService.Activo::descripcion, 320),
                FxUtil.col("Area", ActivosService.Activo::area, 130),
                FxUtil.colNum("Valor", a -> FxUtil.money(a.valorInicial()), 130),
                FxUtil.colNum("Depreciacion", a -> FxUtil.money(a.depreciacionAcum()), 130),
                FxUtil.colNum("Valor neto", a -> FxUtil.money(a.valorNeto()), 130),
                FxUtil.col("Estado", ActivosService.Activo::estado, 100));
        Runnable cargar = () -> tabla.getItems().setAll(ctx.app().activos.activos());
        var nuevo = FxUtil.boton("Cargar activo", () -> nuevoActivo(ctx, shell));
        var depreciar = FxUtil.boton("Depreciar periodo", () -> {
            if (!FxUtil.confirmar("Calcular y contabilizar la depreciacion de " + ctx.periodo().descripcion() + "?")) {
                return;
            }
            FxUtil.ejecutar(() -> {
                var c = ctx.app().activos.depreciar(ctx.usuario(), ctx.ejercicio(), ctx.mes());
                FxUtil.info("Depreciacion contabilizada con el comprobante " + c.numeroTexto() + ".");
                cargar.run();
            });
        });
        var consecutivo = FxUtil.botonSec("Consecutivo", () -> FxUtil.reporte("Activos fijos",
                ctx.app().activos.consecutivo()));
        var saldos = FxUtil.botonSec("Saldos", () -> FxUtil.reporte("Saldos de activos",
                ctx.app().activos.saldos()));
        var areas = FxUtil.botonSec("Por area", () -> FxUtil.reporte("Activos por area",
                ctx.app().activos.porArea()));

        VBox top = new VBox(10, FxUtil.h1("Activos fijos tangibles"),
                FxUtil.muted("Fichas, depreciacion lineal y reportes por area."),
                FxUtil.acciones(nuevo, depreciar, consecutivo, saldos, areas));
        VBox centro = FxUtil.tarjeta(null, tabla);
        VBox.setVgrow(tabla, Priority.ALWAYS);
        VBox.setVgrow(centro, Priority.ALWAYS);
        raiz.setTop(top);
        raiz.setCenter(centro);
        cargar.run();
        return raiz;
    }

    private static void nuevoActivo(FxContext ctx, FxShell shell) {
        TextField inventario = FxUtil.texto("Numero de inventario");
        TextField descripcion = FxUtil.texto("Descripcion");
        TextField area = FxUtil.texto("Area");
        ComboBox<Cuenta> cuenta = FxUtil.cuentaCombo(ctx.app().cuentas.afectables());
        cuenta.getItems().stream().filter(c -> c.codigo().equals("121")).findFirst().ifPresent(cuenta::setValue);
        ComboBox<Cuenta> depreciacion = FxUtil.cuentaCombo(ctx.app().cuentas.afectables());
        depreciacion.getItems().stream().filter(c -> c.codigo().equals("122")).findFirst()
                .ifPresent(depreciacion::setValue);
        TextField valor = FxUtil.texto("0.00");
        TextField residual = FxUtil.texto("0.00");
        TextField vida = FxUtil.texto("60");
        DatePicker alta = FxUtil.fecha(LocalDate.now());
        ComboBox<String> tipo = FxUtil.combo(List.of("TANGIBLE", "OTRO"));
        tipo.setValue("TANGIBLE");
        VBox caja = new VBox(10, FxUtil.campo("Inventario", inventario), FxUtil.campo("Descripcion", descripcion),
                FxUtil.campo("Area", area), FxUtil.campo("Cuenta del activo", cuenta),
                FxUtil.campo("Cuenta de depreciacion", depreciacion), FxUtil.campo("Valor inicial", valor),
                FxUtil.campo("Valor residual", residual), FxUtil.campo("Vida util (meses)", vida),
                FxUtil.campo("Fecha de alta", alta), FxUtil.campo("Tipo", tipo));
        caja.setPrefWidth(460);
        dialogo("Cargar activo fijo", caja, "Cargar", () -> {
            ctx.app().activos.cargar(ctx.usuario(), inventario.getText(), descripcion.getText(), area.getText(),
                    cuenta.getValue().codigo(), FxUtil.decimal(valor.getText()),
                    FxUtil.decimal(residual.getText()), Integer.parseInt(vida.getText().trim()),
                    alta.getValue(), tipo.getValue(), depreciacion.getValue().codigo());
            shell.recargar();
        });
    }

    // ------------------------------------------------------------ nominas

    public static Parent nominas(FxContext ctx, FxShell shell) {
        BorderPane raiz = new BorderPane();
        raiz.setPadding(new Insets(2));
        TableView<NominaService.Trabajador> trabajadores = FxUtil.tabla(
                FxUtil.col("Codigo", NominaService.Trabajador::codigo, 100),
                FxUtil.col("Nombre", NominaService.Trabajador::nombre, 320),
                FxUtil.col("Categoria", NominaService.Trabajador::categoria, 130),
                FxUtil.colNum("Salario base", t -> FxUtil.money(t.salarioBase()), 140),
                FxUtil.colNum("Dias vacaciones", t -> t.diasVacaciones().toPlainString(), 120),
                FxUtil.colNum("Importe vacaciones", t -> FxUtil.money(t.importeVacaciones()), 150));
        TableView<NominaService.Nomina> nominas = FxUtil.tabla(
                FxUtil.col("No.", n -> String.valueOf(n.id()), 70),
                FxUtil.col("Tipo", NominaService.Nomina::tipo, 110),
                FxUtil.col("Fecha", n -> FxUtil.fechaTexto(n.fecha()), 110),
                FxUtil.colNum("Total", n -> FxUtil.money(n.total()), 140),
                FxUtil.col("Estado", NominaService.Nomina::estado, 110));
        Runnable cargar = () -> {
            trabajadores.getItems().setAll(ctx.app().nomina.trabajadores());
            nominas.getItems().setAll(ctx.app().nomina.nominas(ctx.ejercicio(), ctx.mes()));
        };
        var nuevo = FxUtil.boton("Nuevo trabajador", () -> nuevoTrabajador(ctx, shell));
        var calcular = FxUtil.boton("Calcular nomina", () -> calcularNomina(ctx, shell));
        var reporte = FxUtil.botonSec("Reporte de nomina", () -> {
            NominaService.Nomina n = nominas.getSelectionModel().getSelectedItem();
            if (n == null) {
                FxUtil.info("Seleccione una nomina.");
                return;
            }
            FxUtil.reporte("Nomina " + n.id(), ctx.app().nomina.reporteNomina(n.id()));
        });
        var vacaciones = FxUtil.botonSec("Submayor de vacaciones", () -> FxUtil.reporte("Vacaciones",
                ctx.app().nomina.submayorVacaciones()));
        var alerta = FxUtil.botonSec("Alerta 20 dias", () -> FxUtil.reporte("Alerta de vacaciones",
                ctx.app().nomina.alerta20Dias()));

        VBox top = new VBox(10, FxUtil.h1("Nominas"),
                FxUtil.muted("Trabajadores, calculo de nomina, retenciones y vacaciones."),
                FxUtil.acciones(nuevo, calcular, reporte, vacaciones, alerta));
        VBox cajaTrabajadores = FxUtil.tarjeta("Trabajadores", trabajadores);
        VBox cajaNominas = FxUtil.tarjeta("Nominas del periodo", nominas);
        VBox.setVgrow(trabajadores, Priority.ALWAYS);
        VBox.setVgrow(nominas, Priority.ALWAYS);
        VBox centro = new VBox(12, cajaTrabajadores, cajaNominas);
        VBox.setVgrow(centro, Priority.ALWAYS);
        raiz.setTop(top);
        raiz.setCenter(centro);
        cargar.run();
        return raiz;
    }

    private static void nuevoTrabajador(FxContext ctx, FxShell shell) {
        TextField codigo = FxUtil.texto("Codigo");
        TextField nombre = FxUtil.texto("Nombre");
        TextField salario = FxUtil.texto("0.00");
        TextField categoria = FxUtil.texto("Categoria");
        VBox caja = new VBox(10, FxUtil.campo("Codigo", codigo), FxUtil.campo("Nombre", nombre),
                FxUtil.campo("Salario base", salario), FxUtil.campo("Categoria", categoria));
        caja.setPrefWidth(420);
        dialogo("Nuevo trabajador", caja, "Crear", () -> {
            ctx.app().nomina.crearTrabajador(ctx.usuario(), codigo.getText(), nombre.getText(),
                    FxUtil.decimal(salario.getText()), categoria.getText());
            shell.recargar();
        });
    }

    private static void calcularNomina(FxContext ctx, FxShell shell) {
        List<NominaService.Trabajador> trabajadores = ctx.app().nomina.trabajadores();
        if (trabajadores.isEmpty()) {
            FxUtil.info("No hay trabajadores registrados.");
            return;
        }
        ComboBox<String> tipo = FxUtil.combo(List.of("SUELDO", "JORNAL", "VACACIONES"));
        tipo.setValue("SUELDO");
        DatePicker fecha = FxUtil.fecha(LocalDate.now());
        VBox filas = new VBox(6);
        List<TextField> dias = new ArrayList<>();
        List<TextField> otros = new ArrayList<>();
        for (NominaService.Trabajador t : trabajadores) {
            TextField d = new TextField("30");
            d.setPrefWidth(90);
            TextField o = new TextField("0");
            o.setPrefWidth(110);
            dias.add(d);
            otros.add(o);
            HBox fila = new HBox(8, new Label(t.codigo() + " - " + t.nombre()), FxUtil.espacio(),
                    new Label("Dias"), d, new Label("Otros desc."), o,
                    new Label("Salario " + FxUtil.money(t.salarioBase())));
            fila.setAlignment(Pos.CENTER_LEFT);
            filas.getChildren().add(fila);
        }
        VBox caja = new VBox(12, new HBox(10, FxUtil.campo("Tipo", tipo), FxUtil.campo("Fecha", fecha)), filas);
        caja.setPrefWidth(820);
        dialogo("Calcular nomina", caja, "Calcular", () -> {
            List<NominaService.Entrada> entradas = new ArrayList<>();
            for (int i = 0; i < trabajadores.size(); i++) {
                entradas.add(new NominaService.Entrada(trabajadores.get(i).codigo(),
                        FxUtil.decimal(dias.get(i).getText()), FxUtil.decimal(otros.get(i).getText())));
            }
            var n = ctx.app().nomina.calcular(ctx.usuario(), tipo.getValue(), fecha.getValue(), entradas);
            FxUtil.info("Nomina " + n.id() + " calculada por " + FxUtil.money(n.total()) + " CUP.");
            shell.recargar();
        });
    }

    // ------------------------------------------------------------ lineas de factura

    private static final class LineasEditor extends VBox {
        private final FxContext ctx;
        private final VBox filas = new VBox(6);

        private LineasEditor(FxContext ctx) {
            this.ctx = ctx;
            setSpacing(8);
            getChildren().addAll(new Label("Lineas de la factura"), filas,
                    FxUtil.botonSec("+ Linea", this::agregar));
            agregar();
        }

        private void agregar() {
            filas.getChildren().add(new Fila());
        }

        private List<FacturacionService.Linea> lineas() {
            List<FacturacionService.Linea> resultado = new ArrayList<>();
            for (var nodo : filas.getChildren()) {
                Fila f = (Fila) nodo;
                String descripcion = f.descripcion.getText() == null ? "" : f.descripcion.getText().trim();
                BigDecimal cantidad = FxUtil.decimal(f.cantidad.getText());
                BigDecimal precio = FxUtil.decimal(f.precio.getText());
                if (descripcion.isEmpty() && cantidad.signum() == 0) {
                    continue;
                }
                if (descripcion.isEmpty()) {
                    throw new IllegalArgumentException("Toda linea debe tener descripcion");
                }
                if (cantidad.signum() <= 0) {
                    throw new IllegalArgumentException("La cantidad de " + descripcion + " debe ser mayor que cero");
                }
                resultado.add(new FacturacionService.Linea(f.producto.getValue() == null ? null
                        : f.producto.getValue().codigo(), descripcion, cantidad, precio,
                        FxUtil.decimal(f.descuento.getText())));
            }
            if (resultado.isEmpty()) {
                throw new IllegalArgumentException("La factura debe tener al menos una linea");
            }
            return resultado;
        }

        private final class Fila extends HBox {
            private final ComboBox<InventarioService.Producto> producto = new ComboBox<>();
            private final TextField descripcion = new TextField();
            private final TextField cantidad = new TextField("1");
            private final TextField precio = new TextField("0.00");
            private final TextField descuento = new TextField("0");

            private Fila() {
                super(6);
                setAlignment(Pos.CENTER_LEFT);
                producto.getItems().setAll(ctx.app().inventario.productos());
                producto.setConverter(converter(p -> p.codigo() + " - " + p.nombre()));
                producto.setPrefWidth(260);
                producto.valueProperty().addListener((o, a, b) -> {
                    if (b != null) {
                        descripcion.setText(b.nombre());
                        precio.setText(b.precioUnitario().toPlainString());
                    }
                });
                descripcion.setPromptText("Descripcion");
                descripcion.setPrefWidth(300);
                cantidad.setPrefWidth(80);
                precio.setPrefWidth(110);
                descuento.setPrefWidth(70);
                Button quitar = new Button("×");
                quitar.getStyleClass().add("fx-row-remove");
                quitar.setOnAction(e -> {
                    if (filas.getChildren().size() > 1) {
                        filas.getChildren().remove(this);
                    }
                });
                getChildren().addAll(producto, descripcion, cantidad, precio, descuento, quitar);
                HBox.setHgrow(descripcion, Priority.ALWAYS);
            }
        }
    }
}
