package cu.ekonova.core;

import cu.ekonova.db.Db;

import java.util.List;
import java.util.Optional;

/**
 * Autenticacion y administracion de usuarios (monousuario y multiusuario con
 * roles).
 */
public final class UsuarioService {

    private final Db db;

    public UsuarioService(Db db) {
        this.db = db;
    }

    public Usuario autenticar(String login, String clave) {
        if (login == null || clave == null) {
            throw new ReglaNegocioException("Debe indicar usuario y clave");
        }
        record Fila(String login, String nombre, String rol, String hash, boolean activo) {

        }
        Optional<Fila> fila = db.uno("SELECT login, nombre, rol, clave_hash, activo FROM usuario WHERE login = ?",
                rs -> new Fila(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4),
                        rs.getBoolean(5)), login.trim());
        if (fila.isEmpty() || !fila.get().activo() || !Seguridad.verificar(clave, fila.get().hash())) {
            throw new ReglaNegocioException("Usuario o clave incorrectos");
        }
        return new Usuario(fila.get().login(), fila.get().nombre(), fila.get().rol());
    }

    public List<Usuario> listar() {
        return db.lista("SELECT login, nombre, rol FROM usuario ORDER BY login",
                rs -> new Usuario(rs.getString(1), rs.getString(2), rs.getString(3)));
    }

    public void crear(Usuario actor, String login, String nombre, String rol, String clave) {
        if (!actor.esAdmin()) {
            throw new ReglaNegocioException("Solo un administrador puede crear usuarios");
        }
        if (login == null || !login.matches("[a-zA-Z0-9._-]{3,40}")) {
            throw new ReglaNegocioException("El usuario debe tener entre 3 y 40 caracteres validos");
        }
        if (clave == null || clave.length() < 6) {
            throw new ReglaNegocioException("La clave debe tener al menos 6 caracteres");
        }
        if (!List.of("ADMIN", "CONTADOR", "CONSULTA").contains(rol)) {
            throw new ReglaNegocioException("Rol no valido: use ADMIN, CONTADOR o CONSULTA");
        }
        if (db.existe("SELECT COUNT(*) FROM usuario WHERE login = ?", login)) {
            throw new ReglaNegocioException("Ya existe el usuario " + login);
        }
        db.ejecutar("INSERT INTO usuario (login, nombre, rol, clave_hash, activo) VALUES (?,?,?,?,TRUE)",
                login, nombre, rol, Seguridad.hash(clave));
    }

    public void cambiarClave(Usuario actor, String login, String claveNueva) {
        if (!actor.esAdmin() && !actor.login().equals(login)) {
            throw new ReglaNegocioException("No puede cambiar la clave de otro usuario");
        }
        if (claveNueva == null || claveNueva.length() < 6) {
            throw new ReglaNegocioException("La clave debe tener al menos 6 caracteres");
        }
        db.ejecutar("UPDATE usuario SET clave_hash = ? WHERE login = ?", Seguridad.hash(claveNueva), login);
    }
}
