package cu.ekonova.fx.viewmodel;

/** Contrato de navegacion que implementa la ventana principal. */
public interface Navegador {

    void navegar(String vista);

    void recargar();
}
