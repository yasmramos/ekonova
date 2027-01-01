package cu.ekonova.fx.viewmodel;

import cu.ekonova.Aplicacion;
import cu.ekonova.core.Usuario;
import cu.ekonova.inventario.InventarioService;
import cu.ekonova.reportes.Reporte;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Estado y comandos de inventarios. */
public final class InventarioViewModel extends ViewModel {

    private final Aplicacion app;
    private final Usuario usuario;
    private final Navegador navegador;
    private final ObservableList<InventarioService.Producto> productos = FXCollections.observableArrayList();
    private final ObservableList<InventarioService.Almacen> almacenes = FXCollections.observableArrayList();

    public InventarioViewModel(Aplicacion app, Usuario usuario, Navegador navegador) {
        this.app = app;
        this.usuario = usuario;
        this.navegador = navegador;
        cargar();
    }

    public ObservableList<InventarioService.Producto> productos() {
        return productos;
    }

    public ObservableList<InventarioService.Almacen> almacenes() {
        return almacenes;
    }

    public void cargar() {
        productos.setAll(app.inventario.productos());
        almacenes.setAll(app.inventario.almacenes());
    }

    public List<InventarioService.Almacen> almacenesEnApertura() {
        return almacenes.stream().filter(a -> "EN_APERTURA".equals(a.estado())).toList();
    }

    public void crearAlmacen(String codigo, String nombre) {
        app.inventario.crearAlmacen(usuario, codigo, nombre);
        navegador.recargar();
    }

    public void crearProducto(String codigo, String nombre, String unidad, String almacen,
                              String cuenta, BigDecimal cantidad, BigDecimal importe) {
        app.inventario.crearProducto(usuario, codigo, nombre, unidad, almacen, cuenta);
        app.inventario.abrirProducto(usuario, codigo, cantidad, importe);
        navegador.recargar();
    }

    public void registrarMovimiento(InventarioService.Producto producto, String tipo, LocalDate fecha,
                                    String documento, BigDecimal cantidad, BigDecimal importe,
                                    String contrapartida) {
        var lote = app.inventario.capturarLote(usuario, tipo, fecha,
                List.of(new InventarioService.EntradaMovimiento(producto.almacen(), producto.codigo(),
                        documento, 1, cantidad, importe, null, null, contrapartida)));
        app.inventario.postearLote(usuario, lote);
        cargar();
        avisar("Movimiento posteado correctamente.");
    }

    public void cerrarApertura(String almacen) {
        app.inventario.cerrarAperturaAlmacen(usuario, almacen);
        navegador.recargar();
    }

    public Reporte reporteProductos() {
        return app.inventario.reporteProductos();
    }

    public Reporte reporteSaldos() {
        return app.inventario.reporteSaldos();
    }
}
