package cu.ekonova.fx.viewmodel;

import cu.ekonova.contabilidad.Partida;

import java.time.LocalDate;
import java.util.List;

/** Datos capturados por el formulario de un comprobante. */
public record DatosComprobante(LocalDate fecha, String tipo, String documento, String descripcion,
                               String moneda, List<Partida> partidas, boolean postear) {
}
