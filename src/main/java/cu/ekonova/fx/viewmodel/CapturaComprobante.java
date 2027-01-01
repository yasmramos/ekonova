package cu.ekonova.fx.viewmodel;

import java.util.Optional;

/** La vista captura los datos; el ViewModel decide que hacer con ellos. */
@FunctionalInterface
public interface CapturaComprobante {

    Optional<DatosComprobante> capturar();
}
