package cu.ekonova.fx.viewmodel;

import cu.ekonova.Aplicacion;
import cu.ekonova.auditoria.Auditoria;
import cu.ekonova.auditoria.RespaldoService;
import cu.ekonova.core.Usuario;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

import java.nio.file.Path;

/** Estado y comandos de auditoria y salvas. */
public final class AuditoriaViewModel extends ViewModel {

    private final Aplicacion app;
    private final Usuario usuario;
    private final Confirmador confirmador;
    private final Visor visor;
    private final Navegador navegador;
    private final ObservableList<Auditoria.Registro> trazas = FXCollections.observableArrayList();
    private final ObservableList<RespaldoService.RegistroSalva> salvas = FXCollections.observableArrayList();
    private final ObjectProperty<RespaldoService.RegistroSalva> salvaSeleccionada = new SimpleObjectProperty<>();
    private final Comando crear;
    private final Comando restaurar;
    private final Comando exportar;
    private final Comando reporteTrazas;

    public AuditoriaViewModel(Aplicacion app, Usuario usuario, Confirmador confirmador,
                              Visor visor, Navegador navegador) {
        this.app = app;
        this.usuario = usuario;
        this.confirmador = confirmador;
        this.visor = visor;
        this.navegador = navegador;
        this.crear = comando(this::crearSalva);
        this.restaurar = comando(this::restaurarSalva);
        this.exportar = comando(this::exportarCsv);
        this.reporteTrazas = comando(this::mostrarTrazas);
        cargar();
    }

    public ObservableList<Auditoria.Registro> trazas() {
        return trazas;
    }

    public ObservableList<RespaldoService.RegistroSalva> salvas() {
        return salvas;
    }

    public ObjectProperty<RespaldoService.RegistroSalva> salvaSeleccionadaProperty() {
        return salvaSeleccionada;
    }

    public Comando crear() {
        return crear;
    }

    public Comando restaurar() {
        return restaurar;
    }

    public Comando exportar() {
        return exportar;
    }

    public Comando reporteTrazas() {
        return reporteTrazas;
    }

    public void cargar() {
        trazas.setAll(app.auditoria.listar(200));
        salvas.setAll(app.respaldos.historial());
    }

    private void crearSalva() {
        var ruta = app.respaldos.salvar(usuario, "MANUAL");
        cargar();
        avisar("Salva creada en:\n" + ruta);
    }

    private void restaurarSalva() {
        RespaldoService.RegistroSalva s = salvaSeleccionada.get();
        if (s == null) {
            avisar("Seleccione una salva.");
            return;
        }
        if (!confirmador.confirmar("Restaurar la base desde esta salva?\n" + s.ruta()
                + "\nSe reemplazaran los datos actuales.")) {
            return;
        }
        app.respaldos.restaurar(usuario, Path.of(s.ruta()));
        avisar("Base restaurada desde " + s.ruta());
        navegador.recargar();
    }

    private void exportarCsv() {
        Path dir = app.config.datos().resolve("csv");
        var archivos = app.respaldos.exportarCsv(dir);
        avisar("Exportados " + archivos.size() + " archivos en:\n" + dir);
    }

    private void mostrarTrazas() {
        StringBuilder sb = new StringBuilder("AUDITORIA\n\n");
        for (Auditoria.Registro r : trazas) {
            sb.append(r.fecha()).append("  ").append(r.usuario()).append("  ")
                    .append(r.proceso()).append("  ").append(r.detalle()).append('\n');
        }
        visor.texto("Traza de auditoria", sb.toString());
    }
}
