package cu.ekonova.contabilidad;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record Comprobante(long id, Integer numero, LocalDate fecha, String tipo, String documento,
                          String descripcion, String moneda, BigDecimal tasa, String estado,
                          BigDecimal totalDebe, BigDecimal totalHaber, int ejercicio, int mes,
                          String origen, String creadoPor, LocalDateTime creadoEn,
                          String posteadoPor, LocalDateTime posteadoEn, List<Partida> partidas) {

    public static final String CUADRADO = "CUADRADO";
    public static final String DESCUADRADO = "DESCUADRADO";
    public static final String POSTEADO = "POSTEADO";

    public boolean posteado() {
        return POSTEADO.equals(estado);
    }

    public boolean cuadrado() {
        return totalDebe.compareTo(totalHaber) == 0;
    }

    public BigDecimal diferencia() {
        return totalDebe.subtract(totalHaber);
    }

    public String numeroTexto() {
        return numero == null ? "(sin numero)" : String.format("%06d", numero);
    }
}
