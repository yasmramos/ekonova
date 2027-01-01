package cu.ekonova.contabilidad;

import cu.ekonova.core.Dinero;

import java.math.BigDecimal;

public record Partida(int linea, String cuenta, String descripcion,
                      BigDecimal debe, BigDecimal haber, BigDecimal debeCup, BigDecimal haberCup,
                      String centroCosto) {

    public static Partida de(String cuenta, String descripcion, BigDecimal debe, BigDecimal haber) {
        return new Partida(0, cuenta, descripcion, Dinero.de(debe), Dinero.de(haber),
                Dinero.de(debe), Dinero.de(haber), null);
    }

    public Partida conCentroCosto(String centro) {
        return new Partida(linea, cuenta, descripcion, debe, haber, debeCup, haberCup, centro);
    }

    public Partida conLinea(int nuevaLinea) {
        return new Partida(nuevaLinea, cuenta, descripcion, debe, haber, debeCup, haberCup, centroCosto);
    }

    public Partida convertir(BigDecimal tasa) {
        return new Partida(linea, cuenta, descripcion, debe, haber,
                Dinero.de(debe.multiply(tasa)), Dinero.de(haber.multiply(tasa)), centroCosto);
    }

    public BigDecimal importeCup() {
        return Dinero.de(debeCup.subtract(haberCup));
    }
}
