package cu.ekonova.core;

/**
 * El proceso exige una confirmacion adicional del usuario (por ejemplo, una
 * salva previa).
 */
public class ConfirmacionRequeridaException extends ReglaNegocioException {

    public ConfirmacionRequeridaException(String mensaje) {
        super(mensaje);
    }
}
