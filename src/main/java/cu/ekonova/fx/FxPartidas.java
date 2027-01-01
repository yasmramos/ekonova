package cu.ekonova.fx;

import cu.ekonova.Aplicacion;
import cu.ekonova.contabilidad.Cuenta;
import cu.ekonova.contabilidad.Partida;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Editor de partidas de un comprobante o de la apertura de saldos.
 */
public final class FxPartidas extends VBox {

    private final Aplicacion app;
    private final List<Cuenta> cuentas;
    private final VBox filas = new VBox(6);
    private final Label totalDebe = new Label("0.00");
    private final Label totalHaber = new Label("0.00");
    private final Label diferencia = new Label("0.00");

    public FxPartidas(Aplicacion app) {
        this.app = app;
        this.cuentas = app.cuentas.afectables();
        setSpacing(8);
        getStyleClass().add("fx-partidas");
        getChildren().add(encabezado());
        getChildren().add(filas);
        getChildren().add(pie());
        agregarFila();
        agregarFila();
    }

    public void agregarFila() {
        filas.getChildren().add(new Fila());
        recalcular();
    }

    public List<Partida> partidas() {
        List<Partida> resultado = new ArrayList<>();
        for (var nodo : filas.getChildren()) {
            Fila f = (Fila) nodo;
            Cuenta cuenta = f.cuenta.getValue();
            BigDecimal debe = FxUtil.decimal(f.debe.getText());
            BigDecimal haber = FxUtil.decimal(f.haber.getText());
            String desc = f.descripcion.getText() == null ? "" : f.descripcion.getText().trim();
            if (cuenta == null) {
                if (debe.signum() == 0 && haber.signum() == 0 && desc.isEmpty()) {
                    continue;
                }
                throw new IllegalArgumentException("Seleccione la cuenta de todas las partidas");
            }
            if (debe.signum() < 0 || haber.signum() < 0) {
                throw new IllegalArgumentException("Los importes no pueden ser negativos");
            }
            if (debe.signum() == 0 && haber.signum() == 0) {
                throw new IllegalArgumentException("La partida de " + cuenta.codigo() + " no tiene importe");
            }
            resultado.add(Partida.de(cuenta.codigo(), desc.isEmpty() ? cuenta.nombre() : desc, debe, haber));
        }
        if (resultado.size() < 2) {
            throw new IllegalArgumentException("El comprobante debe tener al menos dos partidas");
        }
        return resultado;
    }

    public BigDecimal totalDebe() {
        return FxUtil.decimal(totalDebe.getText());
    }

    public BigDecimal totalHaber() {
        return FxUtil.decimal(totalHaber.getText());
    }

    private HBox encabezado() {
        HBox h = new HBox(6);
        h.setAlignment(Pos.CENTER_LEFT);
        Label c1 = new Label("Cuenta");
        Label c2 = new Label("Descripcion");
        Label c3 = new Label("Debe");
        Label c4 = new Label("Haber");
        c1.setPrefWidth(300);
        c2.setPrefWidth(330);
        c3.setPrefWidth(110);
        c4.setPrefWidth(110);
        for (Label l : List.of(c1, c2, c3, c4)) {
            l.getStyleClass().add("fx-table-head");
        }
        h.getChildren().addAll(c1, c2, c3, c4);
        return h;
    }

    private HBox pie() {
        HBox h = new HBox(10);
        h.setAlignment(Pos.CENTER_RIGHT);
        Button agregar = FxUtil.botonSec("+ Partida", this::agregarFila);
        totalDebe.getStyleClass().add("fx-total");
        totalHaber.getStyleClass().add("fx-total");
        diferencia.getStyleClass().add("fx-total");
        h.getChildren().addAll(agregar, FxUtil.espacio(),
                new Label("Debe:"), totalDebe, new Label("Haber:"), totalHaber,
                new Label("Diferencia:"), diferencia);
        return h;
    }

    private void recalcular() {
        BigDecimal debe = BigDecimal.ZERO;
        BigDecimal haber = BigDecimal.ZERO;
        for (var nodo : filas.getChildren()) {
            Fila f = (Fila) nodo;
            debe = debe.add(FxUtil.decimal(f.debe.getText()));
            haber = haber.add(FxUtil.decimal(f.haber.getText()));
        }
        totalDebe.setText(FxUtil.money(debe));
        totalHaber.setText(FxUtil.money(haber));
        diferencia.setText(FxUtil.money(debe.subtract(haber)));
        diferencia.getStyleClass().removeAll("fx-ok", "fx-bad");
        diferencia.getStyleClass().add(debe.compareTo(haber) == 0 ? "fx-ok" : "fx-bad");
    }

    private final class Fila extends HBox {

        private final ComboBox<Cuenta> cuenta;
        private final TextField descripcion = new TextField();
        private final TextField debe = new TextField();
        private final TextField haber = new TextField();
        private final Button quitar = new Button("×");

        private Fila() {
            super(6);
            setAlignment(Pos.CENTER_LEFT);
            cuenta = FxUtil.cuentaCombo(cuentas);
            cuenta.setPrefWidth(300);
            cuenta.setMaxWidth(300);
            descripcion.setPromptText("Concepto");
            descripcion.setPrefWidth(330);
            debe.setPromptText("0.00");
            debe.setPrefWidth(110);
            haber.setPromptText("0.00");
            haber.setPrefWidth(110);
            debe.textProperty().addListener((o, a, b) -> recalcular());
            haber.textProperty().addListener((o, a, b) -> recalcular());
            quitar.getStyleClass().add("fx-row-remove");
            quitar.setOnAction(e -> {
                if (filas.getChildren().size() > 1) {
                    filas.getChildren().remove(this);
                    recalcular();
                }
            });
            getChildren().addAll(cuenta, descripcion, debe, haber, quitar);
            HBox.setHgrow(descripcion, Priority.ALWAYS);
        }
    }
}
