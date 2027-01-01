package cu.ekonova.fx;

import cu.ekonova.auditoria.Auditoria;
import cu.ekonova.contabilidad.CierreService;
import cu.ekonova.contabilidad.Periodo;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.util.List;

/** Panel de inicio con indicadores y ultimos procesos. */
public final class FxDashboard {

    private FxDashboard() {
    }

    public static Parent crear(FxContext ctx, FxShell shell) {
        VBox raiz = new VBox(16);
        raiz.setPadding(new Insets(2));
        Periodo p = ctx.periodo();
        CierreService.EstadoCierre estado = ctx.app().cierres.estado(p.ejercicio(), p.mes());

        HBox cabecera = new HBox(12);
        cabecera.setAlignment(Pos.CENTER_LEFT);
        VBox titulos = new VBox(2, FxUtil.h1("Resumen de " + p.descripcion()),
                FxUtil.muted(ctx.entidad() + "  ·  Usuario " + ctx.usuario().nombre()));
        cabecera.getChildren().add(titulos);

        HBox tarjetas = new HBox(14);
        tarjetas.getChildren().addAll(
                tarjeta("PERIODO VIGENTE", p.descripcion(), "Estado " + p.estado(), "fx-stat-green"),
                tarjeta("COMPROBANTES SIN POSTEAR", String.valueOf(estado.comprobantesSinPostear()),
                        "Deben postearse antes del cierre", estado.comprobantesSinPostear() == 0
                                ? "fx-stat-green" : "fx-stat-amber"),
                tarjeta("CIERRE MENSUAL", estado.cuadrado() ? "Listo" : "Pendiente",
                        estado.modulosPendientes().isEmpty() ? "Modulos cerrados" : "Faltan modulos",
                        estado.cuadrado() ? "fx-stat-green" : "fx-stat-amber"),
                tarjeta("ESTADOS FINANCIEROS", estado.estadosEmitidos() ? "Emitidos" : "Pendientes",
                        "Requeridos para el cierre anual",
                        estado.estadosEmitidos() ? "fx-stat-green" : "fx-stat-blue"));
        for (var n : tarjetas.getChildren()) {
            HBox.setHgrow(n, Priority.ALWAYS);
        }

        HBox accesos = new HBox(8,
                FxUtil.boton("Nuevo comprobante", () -> shell.navegar("comprobantes")),
                FxUtil.botonSec("Balance de comprobacion", () -> shell.navegar("balance")),
                FxUtil.botonSec("Cierres", () -> shell.navegar("cierres")),
                FxUtil.botonSec("Reportes", () -> shell.navegar("reportes")),
                FxUtil.botonSec("Salvas y auditoria", () -> shell.navegar("auditoria")));

        HBox modulos = new HBox(8);
        modulos.setAlignment(Pos.CENTER_LEFT);
        modulos.getChildren().add(FxUtil.muted("Modulos pendientes de cierre:"));
        if (estado.modulosPendientes().isEmpty()) {
            modulos.getChildren().add(FxUtil.badge("NINGUNO", "fx-badge-green"));
        } else {
            for (String m : estado.modulosPendientes()) {
                modulos.getChildren().add(FxUtil.badge(m, "fx-badge-amber"));
            }
        }

        TableView<Auditoria.Registro> auditoria = FxUtil.tabla(
                FxUtil.col("Fecha", r -> r.fecha().toString().replace('T', ' '), 160),
                FxUtil.col("Usuario", Auditoria.Registro::usuario, 100),
                FxUtil.col("Proceso", Auditoria.Registro::proceso, 180),
                FxUtil.col("Detalle", r -> r.detalle().replace('\n', ' ').length() > 140 ? r.detalle().replace('\n', ' ').substring(0, 140) + "..." : r.detalle().replace('\n', ' '), 640));
        List<Auditoria.Registro> ultimos = ctx.app().auditoria.listar(12);
        auditoria.getItems().setAll(ultimos);
        auditoria.setPrefHeight(280);

        VBox tarjetaAuditoria = FxUtil.tarjeta("Ultimos procesos", auditoria);
        VBox.setVgrow(auditoria, Priority.ALWAYS);
        VBox.setVgrow(tarjetaAuditoria, Priority.ALWAYS);

        raiz.getChildren().addAll(cabecera, tarjetas, accesos, modulos, tarjetaAuditoria);
        ScrollPane scroll = new ScrollPane(raiz);
        scroll.setFitToWidth(true);
        scroll.getStyleClass().add("fx-scroll");
        return scroll;
    }

    private static VBox tarjeta(String etiqueta, String valor, String detalle, String clase) {
        VBox caja = new VBox(4);
        caja.getStyleClass().addAll("fx-stat", clase);
        Label l = new Label(etiqueta);
        l.getStyleClass().add("fx-stat-label");
        Label v = new Label(valor);
        v.getStyleClass().add("fx-stat-value");
        Label d = new Label(detalle);
        d.getStyleClass().add("fx-stat-detail");
        d.setWrapText(true);
        caja.getChildren().addAll(l, v, d);
        return caja;
    }
}
