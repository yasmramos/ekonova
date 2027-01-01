package cu.ekonova.contabilidad;

import cu.ekonova.auditoria.Auditoria;
import cu.ekonova.core.ReglaNegocioException;
import cu.ekonova.core.Usuario;
import cu.ekonova.db.Db;

import java.util.List;
import java.util.Optional;

/** Plan de cuentas: altas, cambios y bajas con validaciones contables. */
public final class CuentaService {

    private final Db db;
    private final Auditoria auditoria;

    public CuentaService(Db db, Auditoria auditoria) {
        this.db = db;
        this.auditoria = auditoria;
    }

    public List<Cuenta> listar() {
        return db.lista("SELECT codigo, nombre, tipo, naturaleza, padre, nivel, es_nominal, activa "
                + "FROM cuenta ORDER BY codigo", CuentaService::mapear);
    }

    public List<Cuenta> afectables() {
        return db.lista("SELECT c.codigo, c.nombre, c.tipo, c.naturaleza, c.padre, c.nivel, c.es_nominal, c.activa "
                + "FROM cuenta c WHERE c.activa = TRUE AND NOT EXISTS "
                + "(SELECT 1 FROM cuenta h WHERE h.padre = c.codigo) ORDER BY c.codigo", CuentaService::mapear);
    }

    public Optional<Cuenta> buscar(String codigo) {
        return db.uno("SELECT codigo, nombre, tipo, naturaleza, padre, nivel, es_nominal, activa "
                + "FROM cuenta WHERE codigo = ?", CuentaService::mapear, codigo);
    }

    public Cuenta obtener(String codigo) {
        return buscar(codigo).orElseThrow(() ->
                new ReglaNegocioException("La cuenta " + codigo + " no existe en el plan de cuentas"));
    }

    public boolean esAfectable(String codigo) {
        return db.existe("SELECT COUNT(*) FROM cuenta c WHERE c.codigo = ? AND c.activa = TRUE "
                + "AND NOT EXISTS (SELECT 1 FROM cuenta h WHERE h.padre = c.codigo)", codigo);
    }

    public void crear(Usuario usuario, String codigo, String nombre, String tipo, String naturaleza, String padre) {
        if (codigo == null || !codigo.matches("\\d{1,10}")) {
            throw new ReglaNegocioException("El codigo de cuenta debe contener solo digitos (maximo 10)");
        }
        if (nombre == null || nombre.isBlank()) {
            throw new ReglaNegocioException("El nombre de la cuenta es obligatorio");
        }
        if (buscar(codigo).isPresent()) {
            throw new ReglaNegocioException("Ya existe una cuenta con el codigo " + codigo);
        }
        int nivel = 1;
        if (padre != null && !padre.isBlank()) {
            Cuenta p = obtener(padre);
            if (!codigo.startsWith(padre) || codigo.equals(padre)) {
                throw new ReglaNegocioException("El codigo de la subcuenta debe comenzar con el de la cuenta padre");
            }
            nivel = p.nivel() + 1;
        }
        if (tipo == null || tipo.isBlank()) {
            throw new ReglaNegocioException("Debe indicar el tipo de cuenta");
        }
        String naturalezaFinal = (naturaleza == null || naturaleza.isBlank())
                ? ("PASIVO".equals(tipo) || "PATRIMONIO".equals(tipo) || "INGRESO".equals(tipo) ? "ACREEDORA" : "DEUDORA")
                : naturaleza.toUpperCase();
        boolean nominal = "INGRESO".equals(tipo) || "GASTO".equals(tipo) || "COSTO".equals(tipo);
        db.ejecutar("INSERT INTO cuenta (codigo, nombre, tipo, naturaleza, padre, nivel, es_nominal, activa) "
                        + "VALUES (?,?,?,?,?,?,?,TRUE)",
                codigo, nombre.trim(), tipo.toUpperCase(), naturalezaFinal,
                padre == null || padre.isBlank() ? null : padre, nivel, nominal);
        auditoria.registrar(usuario, "CUENTA.CREAR", "cuenta", codigo, "Cuenta creada: " + codigo + " " + nombre);
    }

    public void actualizar(Usuario usuario, String codigo, String nombre, boolean activa) {
        Cuenta cuenta = obtener(codigo);
        if (nombre == null || nombre.isBlank()) {
            throw new ReglaNegocioException("El nombre de la cuenta es obligatorio");
        }
        if (!activa && !puedeDesactivar(codigo)) {
            throw new ReglaNegocioException("No se puede desactivar la cuenta " + codigo
                    + " porque tiene subcuentas o movimientos");
        }
        db.ejecutar("UPDATE cuenta SET nombre = ?, activa = ? WHERE codigo = ?", nombre.trim(), activa, codigo);
        auditoria.registrar(usuario, "CUENTA.ACTUALIZAR", "cuenta", codigo,
                "Cuenta " + cuenta.codigo() + " actualizada; activa=" + activa);
    }

    private boolean puedeDesactivar(String codigo) {
        return !db.existe("SELECT COUNT(*) FROM cuenta WHERE padre = ?", codigo)
                && !db.existe("SELECT COUNT(*) FROM partida WHERE cuenta = ?", codigo);
    }

    public void eliminar(Usuario usuario, String codigo) {
        obtener(codigo);
        if (db.existe("SELECT COUNT(*) FROM cuenta WHERE padre = ?", codigo)) {
            throw new ReglaNegocioException("No se puede borrar la cuenta " + codigo + ": tiene subcuentas");
        }
        if (db.existe("SELECT COUNT(*) FROM partida WHERE cuenta = ?", codigo)) {
            throw new ReglaNegocioException("No se puede borrar la cuenta " + codigo
                    + ": tiene movimientos en el ejercicio economico");
        }
        db.ejecutar("DELETE FROM cuenta WHERE codigo = ?", codigo);
        auditoria.registrar(usuario, "CUENTA.ELIMINAR", "cuenta", codigo, "Cuenta eliminada: " + codigo);
    }

    private static Cuenta mapear(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new Cuenta(
                rs.getString("codigo"),
                rs.getString("nombre"),
                rs.getString("tipo"),
                rs.getString("naturaleza"),
                rs.getString("padre"),
                rs.getInt("nivel"),
                rs.getBoolean("es_nominal"),
                rs.getBoolean("activa"));
    }
}
