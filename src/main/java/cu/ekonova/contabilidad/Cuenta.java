package cu.ekonova.contabilidad;

public record Cuenta(String codigo, String nombre, String tipo, String naturaleza,
                     String padre, int nivel, boolean esNominal, boolean activa) {

    public boolean deudora() {
        return "DEUDORA".equals(naturaleza);
    }

    public String descripcionCompleta() {
        return codigo + " - " + nombre;
    }
}
