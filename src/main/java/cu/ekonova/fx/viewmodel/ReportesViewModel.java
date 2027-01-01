package cu.ekonova.fx.viewmodel;

import cu.ekonova.Aplicacion;
import cu.ekonova.contabilidad.Cuenta;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Estado y comandos de la pantalla de reportes. */
public final class ReportesViewModel extends ViewModel {

    private static final Map<String, String> REPORTES = new LinkedHashMap<>();

    static {
        REPORTES.put("balance", "Balance General");
        REPORTES.put("resultados", "Estado de Resultados");
        REPORTES.put("comprobacion", "Balance de Comprobacion");
        REPORTES.put("comprobantes", "Edicion de Comprobantes");
        REPORTES.put("listado", "Listado de Comprobantes");
        REPORTES.put("mayor", "Mayor por Cuenta");
        REPORTES.put("inventario", "Inventario de Productos");
        REPORTES.put("vacaciones", "Submayor de Vacaciones");
        REPORTES.put("edades", "Analisis de Edades");
        REPORTES.put("activos", "Consecutivo de Activos");
        REPORTES.put("auditoria", "Traza de Auditoria");
    }

    private final Aplicacion app;
    private final GeneradorReporte generador;
    private final ObservableList<String> tipos = FXCollections.observableArrayList(REPORTES.keySet());
    private final ObservableList<Cuenta> cuentas = FXCollections.observableArrayList();
    private final ObjectProperty<String> tipo = new SimpleObjectProperty<>("balance");
    private final ObjectProperty<Cuenta> cuenta = new SimpleObjectProperty<>();
    private final ObjectProperty<LocalDate> corte = new SimpleObjectProperty<>(LocalDate.now());
    private final StringProperty salida = new SimpleStringProperty("");
    private final Comando generar;
    private final Comando guardar;
    private final Comando imprimir;

    public ReportesViewModel(Aplicacion app, GeneradorReporte generador) {
        this.app = app;
        this.generador = generador;
        cuentas.setAll(app.cuentas.afectables());
        cuenta.set(cuentas.stream().filter(c -> c.codigo().equals("101")).findFirst()
                .orElse(cuentas.isEmpty() ? null : cuentas.get(0)));
        this.generar = comando(this::generarReporte);
        this.guardar = comando(this::guardarReporte);
        this.imprimir = comando(() -> avisar(
                "Use el dialogo de impresion del sistema desde el archivo guardado."));
    }

    public ObservableList<String> tipos() {
        return tipos;
    }

    public ObservableList<Cuenta> cuentas() {
        return cuentas;
    }

    public Map<String, String> nombres() {
        return REPORTES;
    }

    public ObjectProperty<String> tipoProperty() {
        return tipo;
    }

    public ObjectProperty<Cuenta> cuentaProperty() {
        return cuenta;
    }

    public ObjectProperty<LocalDate> corteProperty() {
        return corte;
    }

    public StringProperty salidaProperty() {
        return salida;
    }

    public Comando generar() {
        return generar;
    }

    public Comando guardar() {
        return guardar;
    }

    public Comando imprimir() {
        return imprimir;
    }

    private void generarReporte() {
        String clave = tipo.get();
        String solicitud = "mayor".equals(clave) && cuenta.get() != null
                ? "mayor:" + cuenta.get().codigo() : clave;
        salida.set(generador.generar(solicitud));
    }

    private void guardarReporte() {
        if (salida.get() == null || salida.get().isBlank()) {
            avisar("Genere un reporte antes de guardar.");
            return;
        }
        try {
            Path dir = app.config.rutaReportes();
            Files.createDirectories(dir);
            Path archivo = dir.resolve("reporte-" + tipo.get() + "-"
                    + LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE) + ".txt");
            Files.writeString(archivo, salida.get(), StandardCharsets.UTF_8);
            avisar("Reporte guardado en:\n" + archivo);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
