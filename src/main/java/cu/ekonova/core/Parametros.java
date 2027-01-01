package cu.ekonova.core;

import cu.ekonova.db.Db;

import java.math.BigDecimal;
import java.util.List;

/**
 * Parametros configurables del sistema.
 */
public final class Parametros {

    private final Db db;

    public Parametros(Db db) {
        this.db = db;
    }

    public String texto(String clave) {
        return db.uno("SELECT valor FROM parametro WHERE clave = ?", rs -> rs.getString(1), clave)
                .orElseThrow(() -> new ReglaNegocioException("Falta el parametro " + clave));
    }

    public BigDecimal decimal(String clave) {
        return new BigDecimal(texto(clave));
    }

    public List<String> lista(String clave) {
        return List.of(texto(clave).split(","));
    }

    public void guardar(String clave, String valor) {
        if (db.existe("SELECT COUNT(*) FROM parametro WHERE clave = ?", clave)) {
            db.ejecutar("UPDATE parametro SET valor = ? WHERE clave = ?", valor, clave);
        } else {
            db.ejecutar("INSERT INTO parametro (clave, valor, descripcion) VALUES (?,?,?)", clave, valor, "");
        }
    }
}
