package cu.ekonova.fx.viewmodel;

import cu.ekonova.Aplicacion;
import cu.ekonova.contabilidad.Cuenta;
import cu.ekonova.contabilidad.MayorService;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

/** Estado y comandos del mayor por cuenta. */
public final class MayorViewModel extends ViewModel {

    private final Aplicacion app;
    private final int ejercicio;
    private final ObservableList<Cuenta> cuentas = FXCollections.observableArrayList();
    private final ObservableList<MayorService.MesMayor> meses = FXCollections.observableArrayList();
    private final ObjectProperty<Cuenta> cuenta = new SimpleObjectProperty<>();
    private final IntegerProperty hasta;
    private final ObjectProperty<MayorService.MayorCuenta> resultado = new SimpleObjectProperty<>();
    private final Visor visor;
    private final Comando verReporte;

    public MayorViewModel(Aplicacion app, int ejercicio, int mes, Visor visor) {
        this.app = app;
        this.ejercicio = ejercicio;
        this.visor = visor;
        this.hasta = new SimpleIntegerProperty(mes);
        cuentas.setAll(app.cuentas.afectables());
        cuenta.set(cuentas.stream().filter(c -> c.codigo().equals("101")).findFirst()
                .orElse(cuentas.isEmpty() ? null : cuentas.get(0)));
        this.verReporte = comando(this::mostrarReporte);
        cuenta.addListener((o, a, b) -> cargar());
        hasta.addListener((o, a, b) -> cargar());
        cargar();
    }

    public ObservableList<Cuenta> cuentas() {
        return cuentas;
    }

    public ObservableList<MayorService.MesMayor> meses() {
        return meses;
    }

    public ObjectProperty<Cuenta> cuentaProperty() {
        return cuenta;
    }

    public IntegerProperty hastaProperty() {
        return hasta;
    }

    public ObjectProperty<MayorService.MayorCuenta> resultadoProperty() {
        return resultado;
    }

    public Comando verReporte() {
        return verReporte;
    }

    public void cargar() {
        if (cuenta.get() == null) {
            meses.clear();
            resultado.set(null);
            return;
        }
        MayorService.MayorCuenta m = app.mayor.mayor(cuenta.get().codigo(), ejercicio, hasta.get());
        resultado.set(m);
        meses.setAll(m.meses());
    }

    private void mostrarReporte() {
        MayorService.MayorCuenta m = resultado.get();
        if (m == null) {
            avisar("Seleccione una cuenta.");
            return;
        }
        visor.reporte("Mayor de " + m.nombre(),
                app.reportes.consultaMayor(m.cuenta(), ejercicio, hasta.get()));
    }
}
