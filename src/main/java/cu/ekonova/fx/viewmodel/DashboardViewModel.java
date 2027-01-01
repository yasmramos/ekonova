package cu.ekonova.fx.viewmodel;

import cu.ekonova.Aplicacion;
import cu.ekonova.auditoria.Auditoria;
import cu.ekonova.contabilidad.CierreService;
import cu.ekonova.contabilidad.Periodo;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

/** Estado y comandos del panel de inicio. */
public final class DashboardViewModel extends ViewModel {

    private final Periodo periodo;
    private final CierreService.EstadoCierre estado;
    private final ObservableList<Auditoria.Registro> auditoria = FXCollections.observableArrayList();
    private final ObservableList<String> modulosPendientes = FXCollections.observableArrayList();
    private final Navegador navegador;

    public DashboardViewModel(Aplicacion app, Navegador navegador) {
        this.navegador = navegador;
        this.periodo = app.periodos.vigente();
        this.estado = app.cierres.estado(periodo.ejercicio(), periodo.mes());
        auditoria.setAll(app.auditoria.listar(12));
        modulosPendientes.setAll(estado.modulosPendientes());
    }

    public Periodo periodo() {
        return periodo;
    }

    public CierreService.EstadoCierre estado() {
        return estado;
    }

    public ObservableList<Auditoria.Registro> auditoria() {
        return auditoria;
    }

    public ObservableList<String> modulosPendientes() {
        return modulosPendientes;
    }

    public Comando ir(String vista) {
        return comando(() -> navegador.navegar(vista));
    }
}
