package cu.ekonova.fx.viewmodel;

import cu.ekonova.reportes.Reporte;

/** Salida de texto y reportes que la vista presenta al usuario. */
public interface Visor {

    void texto(String titulo, String contenido);

    void reporte(String titulo, Reporte reporte);
}
