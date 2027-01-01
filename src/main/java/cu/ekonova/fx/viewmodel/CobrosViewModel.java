package cu.ekonova.fx.viewmodel;

import cu.ekonova.Aplicacion;
import cu.ekonova.caja.CajaService;
import cu.ekonova.contabilidad.Periodo;
import cu.ekonova.core.Usuario;
import cu.ekonova.cobros.CobrosService;
import cu.ekonova.reportes.Reporte;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Estado y comandos de cobros y pagos. */
public final class CobrosViewModel extends ViewModel {

    private final Aplicacion app;
    private final Usuario usuario;
    private final Periodo periodo;
    private final Navegador navegador;
    private final StringProperty tipo = new SimpleStringProperty("CXC");
    private final BooleanProperty soloPendientes = new SimpleBooleanProperty(true);
    private final ObservableList<CobrosService.Documento> documentos = FXCollections.observableArrayList();

    public CobrosViewModel(Aplicacion app, Usuario usuario, Periodo periodo, Navegador navegador) {
        this.app = app;
        this.usuario = usuario;
        this.periodo = periodo;
        this.navegador = navegador;
        tipo.addListener((o, a, b) -> cargar());
        soloPendientes.addListener((o, a, b) -> cargar());
        cargar();
    }

    public StringProperty tipoProperty() {
        return tipo;
    }

    public BooleanProperty soloPendientesProperty() {
        return soloPendientes;
    }

    public ObservableList<CobrosService.Documento> documentos() {
        return documentos;
    }

    public void cargar() {
        documentos.setAll(app.cobros.documentos(tipo.get(), null, soloPendientes.get()));
    }

    public List<CobrosService.Tercero> terceros(String tipo) {
        return app.cobros.terceros(tipo);
    }

    public List<CajaService.CuentaBanco> cuentasBanco() {
        return app.caja.cuentas();
    }

    public void registrarCxC(String tercero, String documento, LocalDate fecha, LocalDate vencimiento,
                             BigDecimal importe, String moneda) {
        app.cobros.registrarCxC(usuario, tercero, documento, fecha, vencimiento, importe, moneda);
        navegador.recargar();
    }

    public void registrarCxP(String tercero, String documento, LocalDate fecha, LocalDate vencimiento,
                             BigDecimal importe, String moneda, String cuentaGasto) {
        app.cobros.registrarCxP(usuario, tercero, documento, fecha, vencimiento, importe, moneda, cuentaGasto);
        navegador.recargar();
    }

    public void cobrar(CobrosService.Documento documento, LocalDate fecha, BigDecimal importe,
                       String cuentaContable) {
        app.cobros.cobrar(usuario, documento.tercero(), documento.documento(), fecha, importe,
                cuentaContable, List.of(new CobrosService.Aplicacion(documento.id(), importe)));
        avisar("Operacion registrada correctamente.");
        navegador.recargar();
    }

    public void pagar(CobrosService.Documento documento, LocalDate fecha, BigDecimal importe,
                      String cuentaContable) {
        app.cobros.pagar(usuario, documento.tercero(), documento.documento(), fecha, importe,
                cuentaContable, List.of(new CobrosService.Aplicacion(documento.id(), importe)));
        avisar("Operacion registrada correctamente.");
        navegador.recargar();
    }

    public Reporte edades() {
        return app.cobros.reporteEdades(tipo.get(), LocalDate.now());
    }

    public Reporte submayor(CobrosService.Documento documento) {
        return app.cobros.submayor(documento.tercero());
    }

    public Reporte registroOperaciones() {
        return app.cobros.registroOperaciones(tipo.get(), periodo.inicio(), periodo.fin());
    }
}
