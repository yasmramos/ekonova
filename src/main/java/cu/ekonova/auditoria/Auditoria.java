package cu.ekonova.auditoria;

import cu.ekonova.core.Usuario;
import cu.ekonova.db.Db;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Traza de todos los procesos del sistema (requisitos 3 y 5 de la Resolucion
 * 340/2004).
 */
public final class Auditoria {

    public record Registro(long id, LocalDateTime fecha, String usuario, String proceso,
            String entidad, String entidadId, String detalle) {

    }

    private final Db db;

    public Auditoria(Db db) {
        this.db = db;
    }

    public void registrar(Usuario usuario, String proceso, String entidad, Object entidadId, String detalle) {
        db.ejecutar("INSERT INTO auditoria (fecha, usuario, proceso, entidad, entidad_id, detalle) VALUES (?,?,?,?,?,?)",
                LocalDateTime.now(),
                usuario == null ? "sistema" : usuario.login(),
                proceso,
                entidad,
                entidadId == null ? null : String.valueOf(entidadId),
                detalle == null ? "" : (detalle.length() > 990 ? detalle.substring(0, 990) : detalle));
    }

    public void registrar(Usuario usuario, String proceso, String detalle) {
        registrar(usuario, proceso, null, null, detalle);
    }

    public List<Registro> listar(int limite) {
        return db.lista("SELECT id, fecha, usuario, proceso, entidad, entidad_id, detalle FROM auditoria "
                + "ORDER BY id DESC LIMIT ?", rs -> new Registro(
                        rs.getLong("id"),
                        rs.getTimestamp("fecha").toLocalDateTime(),
                        rs.getString("usuario"),
                        rs.getString("proceso"),
                        rs.getString("entidad"),
                        rs.getString("entidad_id"),
                        rs.getString("detalle")), limite);
    }

    public List<Registro> listarPorProceso(String proceso, int limite) {
        return db.lista("SELECT id, fecha, usuario, proceso, entidad, entidad_id, detalle FROM auditoria "
                + "WHERE proceso = ? ORDER BY id DESC LIMIT ?", rs -> new Registro(
                        rs.getLong("id"),
                        rs.getTimestamp("fecha").toLocalDateTime(),
                        rs.getString("usuario"),
                        rs.getString("proceso"),
                        rs.getString("entidad"),
                        rs.getString("entidad_id"),
                        rs.getString("detalle")), proceso, limite);
    }
}
