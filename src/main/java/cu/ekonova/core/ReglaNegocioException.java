package cu.ekonova.core;

/**
 * Violacion de una regla contable o de negocio; se muestra al usuario en
 * lenguaje claro.
 */
public class ReglaNegocioException extends RuntimeException {

    public ReglaNegocioException(String mensaje) {
        super(mensaje);
    }

    public ReglaNegocioException(String mensaje, Throwable causa) {
        super(mensaje, causa);
    }
}
