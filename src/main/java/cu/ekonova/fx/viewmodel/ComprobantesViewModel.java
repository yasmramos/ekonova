package cu.ekonova.fx.viewmodel;

import cu.ekonova.Aplicacion;
import cu.ekonova.contabilidad.Comprobante;
import cu.ekonova.core.Usuario;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

import java.util.List;
import java.util.Optional;

/** Estado y comandos de la pantalla de comprobantes. */
public final class ComprobantesViewModel extends ViewModel {

    private final Aplicacion app;
    private final Usuario usuario;
    private final int ejercicio;
    private final CapturaComprobante captura;
    private final Confirmador confirmador;
    private final Visor visor;
    private final ObservableList<Comprobante> comprobantes = FXCollections.observableArrayList();
    private final IntegerProperty mes;
    private final StringProperty estado = new SimpleStringProperty("TODOS");
    private final StringProperty filtro = new SimpleStringProperty("");
    private final ObjectProperty<Comprobante> seleccionado = new SimpleObjectProperty<>();
    private final Comando nuevo;
    private final Comando ver;
    private final Comando postear;
    private final Comando eliminar;

    public ComprobantesViewModel(Aplicacion app, Usuario usuario, int ejercicio, int mes,
                                 CapturaComprobante captura, Confirmador confirmador, Visor visor) {
        this.app = app;
        this.usuario = usuario;
        this.ejercicio = ejercicio;
        this.captura = captura;
        this.confirmador = confirmador;
        this.visor = visor;
        this.mes = new SimpleIntegerProperty(mes);

        this.nuevo = comando(this::crearComprobante);
        this.ver = comando(this::verComprobante);
        this.postear = comando(this::postearComprobante);
        this.eliminar = comando(this::eliminarComprobante);

        this.mes.addListener((o, a, b) -> cargar());
        this.estado.addListener((o, a, b) -> cargar());
        this.filtro.addListener((o, a, b) -> cargar());
        cargar();
    }

    public ObservableList<Comprobante> comprobantes() {
        return comprobantes;
    }

    public IntegerProperty mesProperty() {
        return mes;
    }

    public StringProperty estadoProperty() {
        return estado;
    }

    public StringProperty filtroProperty() {
        return filtro;
    }

    public ObjectProperty<Comprobante> seleccionadoProperty() {
        return seleccionado;
    }

    public Comando nuevo() {
        return nuevo;
    }

    public Comando ver() {
        return ver;
    }

    public Comando postear() {
        return postear;
    }

    public Comando eliminar() {
        return eliminar;
    }

    public void cargar() {
        String est = "TODOS".equals(estado.get()) ? null : estado.get();
        List<Comprobante> lista = app.comprobantes.listar(ejercicio, mes.get(), est);
        String q = filtro.get() == null ? "" : filtro.get().trim().toLowerCase();
        comprobantes.setAll(lista.stream().filter(c -> q.isEmpty()
                || c.documento().toLowerCase().contains(q)
                || c.descripcion().toLowerCase().contains(q)
                || c.numeroTexto().contains(q)).toList());
    }

    private void crearComprobante() {
        Optional<DatosComprobante> datos = captura.capturar();
        if (datos.isEmpty()) {
            return;
        }
        DatosComprobante d = datos.get();
        Comprobante c = app.comprobantes.crear(usuario, d.fecha(), d.tipo(), d.documento(),
                d.descripcion(), d.moneda(), d.partidas());
        if (d.postear()) {
            c = app.comprobantes.postear(usuario, c.id());
            avisar("Comprobante " + c.numeroTexto() + " posteado al Mayor.");
        } else {
            avisar("Comprobante " + c.numeroTexto() + " guardado como " + c.estado() + ".");
        }
        cargar();
    }

    private void verComprobante() {
        Comprobante c = seleccionado.get();
        if (c == null) {
            avisar("Seleccione un comprobante.");
            return;
        }
        visor.texto("Comprobante " + c.numeroTexto(), app.comprobantes.registroVisual(c));
    }

    private void postearComprobante() {
        Comprobante c = seleccionado.get();
        if (c == null) {
            avisar("Seleccione un comprobante.");
            return;
        }
        app.comprobantes.postear(usuario, c.id());
        cargar();
        avisar("Comprobante " + c.numeroTexto() + " posteado al Mayor.");
    }

    private void eliminarComprobante() {
        Comprobante c = seleccionado.get();
        if (c == null) {
            avisar("Seleccione un comprobante.");
            return;
        }
        if (!confirmador.confirmar("Eliminar el comprobante " + c.numeroTexto() + "?")) {
            return;
        }
        app.comprobantes.eliminar(usuario, c.id());
        cargar();
        avisar("Comprobante " + c.numeroTexto() + " eliminado.");
    }
}
