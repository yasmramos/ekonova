package cu.ekonova.fx.viewmodel;

/** Genera el texto de un reporte a partir de su clave de solicitud. */
@FunctionalInterface
public interface GeneradorReporte {

    String generar(String solicitud);
}
