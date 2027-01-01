package cu.ekonova.fx.viewmodel;

/** Confirmacion de acciones destructivas o irreversibles. */
@FunctionalInterface
public interface Confirmador {

    boolean confirmar(String mensaje);
}
