package cu.ekonova.fx.viewmodel;

import cu.ekonova.Aplicacion;
import cu.ekonova.contabilidad.CierreService;
import cu.ekonova.contabilidad.Comprobante;
import cu.ekonova.contabilidad.Periodo;
import cu.ekonova.core.Usuario;

/** Estado y comandos de cierres y estados financieros. */
public final class CierresViewModel extends ViewModel {

    private final Aplicacion app;
    private final Usuario usuario;
    private final Periodo periodo;
    private final CierreService.EstadoCierre estado;
    private final Confirmador confirmador;
    private final Visor visor;
    private final Navegador navegador;
    private final Comando cerrarMes;
    private final Comando emitirBalance;
    private final Comando emitirResultados;
    private final Comando cerrarNominales;
    private final Comando cerrarAnual;

    public CierresViewModel(Aplicacion app, Usuario usuario, Periodo periodo,
                            Confirmador confirmador, Visor visor, Navegador navegador) {
        this.app = app;
        this.usuario = usuario;
        this.periodo = periodo;
        this.estado = app.cierres.estado(periodo.ejercicio(), periodo.mes());
        this.confirmador = confirmador;
        this.visor = visor;
        this.navegador = navegador;
        this.cerrarMes = comando(this::ejecutarCierreMes);
        this.emitirBalance = comando(() -> emitir("BALANCE GENERAL"));
        this.emitirResultados = comando(() -> emitir("ESTADO DE RESULTADOS"));
        this.cerrarNominales = comando(this::ejecutarCierreNominales);
        this.cerrarAnual = comando(this::ejecutarCierreAnual);
    }

    public Periodo periodo() {
        return periodo;
    }

    public CierreService.EstadoCierre estado() {
        return estado;
    }

    public Comando cerrarMes() {
        return cerrarMes;
    }

    public Comando emitirBalance() {
        return emitirBalance;
    }

    public Comando emitirResultados() {
        return emitirResultados;
    }

    public Comando cerrarNominales() {
        return cerrarNominales;
    }

    public Comando cerrarAnual() {
        return cerrarAnual;
    }

    private void ejecutarCierreMes() {
        if (!confirmador.confirmar("Cerrar el periodo " + periodo.descripcion()
                + "?\nSe realizara una salva automatica antes del cierre.")) {
            return;
        }
        app.cierres.cerrarMensual(usuario, true);
        avisar("Periodo cerrado y salva generada.");
        navegador.recargar();
    }

    private void emitir(String modelo) {
        visor.texto(modelo, app.estados.emitir(usuario, periodo.ejercicio(), periodo.mes(), modelo));
    }

    private void ejecutarCierreNominales() {
        if (!confirmador.confirmar("Cerrar las cuentas nominales del ejercicio "
                + periodo.ejercicio() + "?")) {
            return;
        }
        Comprobante c = app.cierres.cerrarCuentasNominales(usuario, periodo.ejercicio());
        avisar("Cuentas nominales cerradas con el comprobante " + c.numeroTexto() + ".");
        navegador.recargar();
    }

    private void ejecutarCierreAnual() {
        if (!confirmador.confirmar("Cerrar el ejercicio " + periodo.ejercicio()
                + "?\nSe realizara una salva automatica y se abrira el ejercicio siguiente.")) {
            return;
        }
        app.cierres.cerrarAnual(usuario, periodo.ejercicio(), true);
        avisar("Ejercicio cerrado. Se abrio enero de " + (periodo.ejercicio() + 1) + ".");
        navegador.recargar();
    }
}
