package cu.ekonova.contabilidad;

import java.time.LocalDate;
import java.time.YearMonth;

public record Periodo(int ejercicio, int mes, String estado) {

    public static final String ABIERTO = "ABIERTO";
    public static final String CERRADO = "CERRADO";

    public boolean abierto() {
        return ABIERTO.equals(estado);
    }

    public YearMonth yearMonth() {
        return YearMonth.of(ejercicio, mes);
    }

    public LocalDate inicio() {
        return yearMonth().atDay(1);
    }

    public LocalDate fin() {
        return yearMonth().atEndOfMonth();
    }

    public Periodo siguiente() {
        YearMonth siguiente = yearMonth().plusMonths(1);
        return new Periodo(siguiente.getYear(), siguiente.getMonthValue(), ABIERTO);
    }

    public String descripcion() {
        return String.format("%02d/%d", mes, ejercicio);
    }
}
