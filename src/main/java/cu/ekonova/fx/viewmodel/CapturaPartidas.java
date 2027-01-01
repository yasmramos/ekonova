package cu.ekonova.fx.viewmodel;

import cu.ekonova.contabilidad.Partida;

import java.util.List;

/** Captura de las partidas de apertura desde la vista. */
@FunctionalInterface
public interface CapturaPartidas {

    List<Partida> capturar();
}
