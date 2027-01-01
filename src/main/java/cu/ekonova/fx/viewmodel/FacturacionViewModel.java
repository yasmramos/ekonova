package cu.ekonova.fx.viewmodel;

import cu.ekonova.Aplicacion;
import cu.ekonova.contabilidad.Periodo;
import cu.ekonova.core.Usuario;
import cu.ekonova.facturacion.FacturacionService;
import cu.ekonova.reportes.Reporte;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Estado y comandos de facturacion. */
public final class FacturacionViewModel extends ViewModel {

    private final Aplicacion app;
    private final Usuario usuario;
    private final Periodo periodo;
    private final Navegador navegador;
    private final ObservableList<FacturacionService.Factura> facturas = FXCollections.observableArrayList();
    private final ObservableList<FacturacionService.Pedido> pedidos = FXCollections.observableArrayList();

    public FacturacionViewModel(Aplicacion app, Usuario usuario, Periodo periodo, Navegador navegador) {
        this.app = app;
        this.usuario = usuario;
        this.periodo = periodo;
        this.navegador = navegador;
        cargar();
    }

    public ObservableList<FacturacionService.Factura> facturas() {
        return facturas;
    }

    public ObservableList<FacturacionService.Pedido> pedidos() {
        return pedidos;
    }

    public void cargar() {
        facturas.setAll(app.facturacion.facturas(periodo.inicio(), periodo.fin(), null));
        pedidos.setAll(app.facturacion.pedidosPendientes());
    }

    public void emitir(String cliente, LocalDate fecha, LocalDate vencimiento,
                       List<FacturacionService.Linea> lineas, BigDecimal descuento) {
        var f = app.facturacion.emitir(usuario, cliente, fecha, vencimiento, lineas, descuento);
        avisar("Factura " + f.numero() + " emitida por " + f.total() + " CUP.");
        navegador.recargar();
    }

    public void crearPedido(String cliente, LocalDate fecha, List<FacturacionService.Linea> lineas) {
        long id = app.facturacion.crearPedido(usuario, cliente, fecha, lineas);
        avisar("Pedido " + id + " creado.");
        navegador.recargar();
    }

    public void facturarPedido(FacturacionService.Pedido pedido) {
        var f = app.facturacion.facturarPedido(usuario, pedido.id(), LocalDate.now(),
                LocalDate.now().plusDays(30));
        avisar("Pedido facturado como factura " + f.numero() + ".");
        navegador.recargar();
    }

    public void cancelar(FacturacionService.Factura factura, String motivo) {
        app.facturacion.cancelar(usuario, factura.id(), motivo);
        navegador.recargar();
    }

    public Reporte vencimientos() {
        return app.facturacion.reporteVencimientos(LocalDate.now());
    }

    public Reporte relacion() {
        return app.facturacion.reporteFacturas(periodo.inicio(), periodo.fin(), null);
    }
}
