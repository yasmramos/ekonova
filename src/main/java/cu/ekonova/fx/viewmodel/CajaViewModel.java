package cu.ekonova.fx.viewmodel;

import cu.ekonova.Aplicacion;
import cu.ekonova.caja.CajaService;
import cu.ekonova.contabilidad.Periodo;
import cu.ekonova.core.Usuario;
import cu.ekonova.reportes.Reporte;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Estado y comandos de caja y banco. */
public final class CajaViewModel extends ViewModel {

    private final Aplicacion app;
    private final Usuario usuario;
    private final Periodo periodo;
    private final Navegador navegador;
    private final ObservableList<CajaService.CuentaBanco> cuentas = FXCollections.observableArrayList();
    private final ObservableList<CajaService.MovimientoBanco> movimientos = FXCollections.observableArrayList();
    private final ObjectProperty<CajaService.CuentaBanco> cuenta = new SimpleObjectProperty<>();

    public CajaViewModel(Aplicacion app, Usuario usuario, Periodo periodo, Navegador navegador) {
        this.app = app;
        this.usuario = usuario;
        this.periodo = periodo;
        this.navegador = navegador;
        cuentas.setAll(app.caja.cuentas());
        if (!cuentas.isEmpty()) {
            cuenta.set(cuentas.get(0));
        }
        cuenta.addListener((o, a, b) -> cargar());
        cargar();
    }

    public ObservableList<CajaService.CuentaBanco> cuentas() {
        return cuentas;
    }

    public ObservableList<CajaService.MovimientoBanco> movimientos() {
        return movimientos;
    }

    public ObjectProperty<CajaService.CuentaBanco> cuentaProperty() {
        return cuenta;
    }

    public void cargar() {
        CajaService.CuentaBanco c = cuenta.get();
        if (c == null) {
            movimientos.clear();
            return;
        }
        movimientos.setAll(app.caja.movimientos(c.id(), periodo.inicio(), periodo.fin()));
    }

    public void crearCuenta(String banco, String numero, String moneda, String cuentaContable, BigDecimal saldo) {
        app.caja.crearCuenta(usuario, banco, numero, moneda, cuentaContable, saldo);
        navegador.recargar();
    }

    public void registrarMovimiento(CajaService.CuentaBanco cuenta, LocalDate fecha, String referencia,
                                    String descripcion, String tipo, BigDecimal importe, String contrapartida) {
        app.caja.registrarMovimiento(usuario, cuenta.id(), fecha, referencia, descripcion, tipo,
                importe, contrapartida);
        cargar();
    }

    public List<CajaService.MovimientoBanco> pendientes(CajaService.CuentaBanco cuenta) {
        return app.caja.movimientos(cuenta.id(), periodo.inicio(), periodo.fin()).stream()
                .filter(m -> !m.conciliado()).toList();
    }

    public CajaService.Conciliacion conciliar(CajaService.CuentaBanco cuenta, LocalDate fecha,
                                              BigDecimal saldoBanco, List<Long> ids) {
        CajaService.Conciliacion r = app.caja.conciliar(usuario, cuenta.id(), fecha, saldoBanco, ids);
        cargar();
        return r;
    }

    public Reporte flujoCaja() {
        return app.caja.flujoCaja(periodo.inicio(), periodo.fin());
    }
}
