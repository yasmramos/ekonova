package cu.ekonova.fx.viewmodel;

import cu.ekonova.Aplicacion;
import cu.ekonova.contabilidad.Comprobante;
import cu.ekonova.core.Usuario;

/** Estado y comandos de la apertura de saldos. */
public final class AperturaViewModel extends ViewModel {

    private final Aplicacion app;
    private final Usuario usuario;
    private final int ejercicio;
    private final boolean existe;
    private final String estado;
    private final CapturaPartidas captura;
    private final Confirmador confirmador;
    private final Navegador navegador;
    private final Comando registrar;

    public AperturaViewModel(Aplicacion app, Usuario usuario, int ejercicio,
                             CapturaPartidas captura, Confirmador confirmador, Navegador navegador) {
        this.app = app;
        this.usuario = usuario;
        this.ejercicio = ejercicio;
        this.captura = captura;
        this.confirmador = confirmador;
        this.navegador = navegador;
        this.existe = app.apertura.existe(ejercicio);
        this.estado = existe ? app.apertura.estado(ejercicio) : "";
        this.registrar = comando(this::registrarApertura);
    }

    public boolean existe() {
        return existe;
    }

    public String estado() {
        return estado;
    }

    public Comando registrar() {
        return registrar;
    }

    private void registrarApertura() {
        if (!confirmador.confirmar("Registrar la apertura del ejercicio " + ejercicio + "?")) {
            return;
        }
        Comprobante c = app.apertura.abrir(usuario, ejercicio, captura.capturar());
        avisar("Apertura registrada con el comprobante " + c.numeroTexto() + ".");
        navegador.recargar();
    }
}
