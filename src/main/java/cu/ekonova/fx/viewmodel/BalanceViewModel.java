package cu.ekonova.fx.viewmodel;

import cu.ekonova.Aplicacion;
import cu.ekonova.contabilidad.MayorService;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

/** Estado y comandos del balance de comprobacion. */
public final class BalanceViewModel extends ViewModel {

    private final Aplicacion app;
    private final int ejercicio;
    private final IntegerProperty mes;
    private final ObservableList<MayorService.FilaBalance> filas = FXCollections.observableArrayList();
    private final ObjectProperty<MayorService.BalanceComprobacion> balance = new SimpleObjectProperty<>();
    private final BooleanProperty cuadrado = new SimpleBooleanProperty();
    private final Visor visor;
    private final Comando verReporte;

    public BalanceViewModel(Aplicacion app, int ejercicio, int mes, Visor visor) {
        this.app = app;
        this.ejercicio = ejercicio;
        this.visor = visor;
        this.mes = new SimpleIntegerProperty(mes);
        this.verReporte = comando(this::mostrarReporte);
        this.mes.addListener((o, a, b) -> cargar());
        cargar();
    }

    public IntegerProperty mesProperty() {
        return mes;
    }

    public ObservableList<MayorService.FilaBalance> filas() {
        return filas;
    }

    public ObjectProperty<MayorService.BalanceComprobacion> balanceProperty() {
        return balance;
    }

    public BooleanProperty cuadradoProperty() {
        return cuadrado;
    }

    public Comando verReporte() {
        return verReporte;
    }

    public void cargar() {
        MayorService.BalanceComprobacion b = app.mayor.balanceComprobacion(ejercicio, mes.get());
        balance.set(b);
        filas.setAll(b.filas());
        cuadrado.set(b.cuadrado());
    }

    private void mostrarReporte() {
        visor.reporte("Balance de comprobacion",
                app.reportes.balanceComprobacion(ejercicio, mes.get()));
    }
}
