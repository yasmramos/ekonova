package cu.ekonova.fx.viewmodel;

import cu.ekonova.Aplicacion;
import cu.ekonova.contabilidad.Periodo;
import cu.ekonova.core.Usuario;
import cu.ekonova.nomina.NominaService;
import cu.ekonova.reportes.Reporte;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Estado y comandos de nominas. */
public final class NominasViewModel extends ViewModel {

    private final Aplicacion app;
    private final Usuario usuario;
    private final Periodo periodo;
    private final ObservableList<NominaService.Trabajador> trabajadores = FXCollections.observableArrayList();
    private final ObservableList<NominaService.Nomina> nominas = FXCollections.observableArrayList();

    public NominasViewModel(Aplicacion app, Usuario usuario, Periodo periodo) {
        this.app = app;
        this.usuario = usuario;
        this.periodo = periodo;
        cargar();
    }

    public ObservableList<NominaService.Trabajador> trabajadores() {
        return trabajadores;
    }

    public ObservableList<NominaService.Nomina> nominas() {
        return nominas;
    }

    public void cargar() {
        trabajadores.setAll(app.nomina.trabajadores());
        nominas.setAll(app.nomina.nominas(periodo.ejercicio(), periodo.mes()));
    }

    public void crearTrabajador(String codigo, String nombre, BigDecimal salario, String categoria) {
        app.nomina.crearTrabajador(usuario, codigo, nombre, salario, categoria);
        cargar();
    }

    public void calcular(String tipo, LocalDate fecha, List<NominaService.Entrada> entradas) {
        NominaService.Nomina n = app.nomina.calcular(usuario, tipo, fecha, entradas);
        cargar();
        avisar("Nomina " + n.id() + " calculada por " + n.total() + " CUP.");
    }

    public Reporte reporteNomina(NominaService.Nomina nomina) {
        return app.nomina.reporteNomina(nomina.id());
    }

    public Reporte submayorVacaciones() {
        return app.nomina.submayorVacaciones();
    }

    public Reporte alerta20Dias() {
        return app.nomina.alerta20Dias();
    }
}
