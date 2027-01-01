package cu.ekonova.fx.viewmodel;

import cu.ekonova.Aplicacion;
import cu.ekonova.activos.ActivosService;
import cu.ekonova.contabilidad.Comprobante;
import cu.ekonova.contabilidad.Periodo;
import cu.ekonova.core.Usuario;
import cu.ekonova.reportes.Reporte;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Estado y comandos de activos fijos. */
public final class ActivosViewModel extends ViewModel {

    private final Aplicacion app;
    private final Usuario usuario;
    private final Periodo periodo;
    private final ObservableList<ActivosService.Activo> activos = FXCollections.observableArrayList();

    public ActivosViewModel(Aplicacion app, Usuario usuario, Periodo periodo) {
        this.app = app;
        this.usuario = usuario;
        this.periodo = periodo;
        cargar();
    }

    public ObservableList<ActivosService.Activo> activos() {
        return activos;
    }

    public void cargar() {
        activos.setAll(app.activos.activos());
    }

    public void cargarActivo(String inventario, String descripcion, String area, String cuenta,
                             BigDecimal valor, BigDecimal residual, int vida, LocalDate alta,
                             String tipo, String cuentaDepreciacion) {
        app.activos.cargar(usuario, inventario, descripcion, area, cuenta, valor, residual,
                vida, alta, tipo, cuentaDepreciacion);
        cargar();
    }

    public Comprobante depreciar() {
        Comprobante c = app.activos.depreciar(usuario, periodo.ejercicio(), periodo.mes());
        cargar();
        avisar("Depreciacion contabilizada con el comprobante " + c.numeroTexto() + ".");
        return c;
    }

    public Reporte consecutivo() {
        return app.activos.consecutivo();
    }

    public Reporte saldos() {
        return app.activos.saldos();
    }

    public Reporte porArea() {
        return app.activos.porArea();
    }
}
